package com.example.officeagent.tool;

import com.example.officeagent.agent.RequestContext;
import com.example.officeagent.agent.RoundSideEffects;
import com.example.officeagent.agent.StepLogContext;
import com.example.officeagent.config.OfficeAgentProperties;
import com.example.officeagent.domain.MailAttachment;
import com.example.officeagent.domain.Models.ArtifactView;
import com.example.officeagent.domain.Models.Employee;
import com.example.officeagent.domain.Models.ReportView;
import com.example.officeagent.domain.PendingWriteAction;
import com.example.officeagent.repository.OfficeRepository;
import com.example.officeagent.service.AgentAuditService;
import com.example.officeagent.service.AgentMetrics;
import com.example.officeagent.service.ArtifactStorageService;
import com.example.officeagent.service.ComplianceGuardService;
import com.example.officeagent.service.ContactDirectoryService;
import com.example.officeagent.service.NotificationService;
import com.example.officeagent.service.SmtpMailService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Component
public class MailTool {

    private final OfficeAgentProperties properties;
    private final ContactDirectoryService contactDirectoryService;
    private final AgentAuditService agentAuditService;
    private final NotificationService notificationService;
    private final AgentMetrics agentMetrics;
    private final ObjectProvider<SmtpMailService> smtpMailService;
    private final ArtifactStorageService artifactStorageService;
    private final OfficeRepository officeRepository;
    private final ComplianceGuardService complianceGuardService;

    public MailTool(OfficeAgentProperties properties,
                    ContactDirectoryService contactDirectoryService,
                    AgentAuditService agentAuditService,
                    NotificationService notificationService,
                    AgentMetrics agentMetrics,
                    ObjectProvider<SmtpMailService> smtpMailService,
                    ArtifactStorageService artifactStorageService,
                    OfficeRepository officeRepository,
                    ComplianceGuardService complianceGuardService) {
        this.properties = properties;
        this.contactDirectoryService = contactDirectoryService;
        this.agentAuditService = agentAuditService;
        this.notificationService = notificationService;
        this.agentMetrics = agentMetrics;
        this.smtpMailService = smtpMailService;
        this.artifactStorageService = artifactStorageService;
        this.officeRepository = officeRepository;
        this.complianceGuardService = complianceGuardService;
    }

    /**
     * 发送邮件（支持产物附件、汇报 Markdown 附件与合规护栏）。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录收件人、主题、附件编号与 confirm 参数</li>
     *   <li>委托 doSend 解析附件、合规预检、确认门控与 SMTP/Mock 发送</li>
     *   <li>返回发送结果或需用户二次确认的拦截提示</li>
     * </ol>
     */
    @Tool(description = "发送邮件。收件人可为邮箱或姓名（自动解析通讯录）。"
            + "可附带已生成产物：artifactNos 填 ART… 编号（多个用逗号分隔，如 PPT/图表），"
            + "reportNo 填 RPT… 可将 Markdown 汇报作为 .md 附件。"
            + "当 write-confirm-required=true 时，必须传 confirm=true 才会发送。"
            + "典型链路：generateSalesPptx → sendEmail(artifactNos=ART…, confirm=true)。")
    public String sendEmail(
            @ToolParam(description = "收件人邮箱或姓名") String to,
            @ToolParam(description = "邮件主题") String subject,
            @ToolParam(description = "邮件正文") String body,
            @ToolParam(description = "附件产物编号，多个逗号分隔，可空，如 ART2026072512000012") String artifactNos,
            @ToolParam(description = "汇报编号 RPT…，可空；将 content_md 作为 .md 附件") String reportNo,
            @ToolParam(description = "二次确认：true 才发送") boolean confirm,
            @ToolParam(description = "双人确认（超大金额/群发）：true 表示已双人确认") String dualConfirm) {
        String params = "to=" + to + ", subject=" + subject
                + ", artifactNos=" + artifactNos + ", reportNo=" + reportNo
                + ", confirm=" + confirm + ", dual=" + dualConfirm;
        return StepLogContext.run("sendEmail", params,
                () -> doSend(to, subject, body, artifactNos, reportNo, confirm, dualConfirm));
    }

    /**
     * 邮件发送核心实现（附件解析 → 合规 → 确认 → SMTP/Mock）。
     * <p>核心流程：
     * <ol>
     *   <li>调用 resolveAttachments 加载 ART/RPT 附件，ComplianceGuardService 外发预检与正文脱敏</li>
     *   <li>write-confirm-required 且 confirm=false 时登记 PendingWriteAction 并拦截</li>
     *   <li>解析收件人邮箱，Mock 或 SmtpMailService 发送，recordOutbound 审计并通知</li>
     * </ol>
     */
    private String doSend(String to, String subject, String body,
                          String artifactNos, String reportNo, boolean confirm, String dualConfirm) {
        AttachmentBundle bundle;
        try {
            bundle = resolveAttachments(artifactNos, reportNo);
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }

        String attachSummary = bundle.summary();
        int recipientCount = 1;
        if (StringUtils.hasText(to) && (to.contains(";") || to.contains(","))) {
            recipientCount = (int) Arrays.stream(to.split("[,;]+")).filter(StringUtils::hasText).count();
        }
        boolean dual = dualConfirm != null && ("true".equalsIgnoreCase(dualConfirm.trim()) || "1".equals(dualConfirm.trim()));
        var guard = complianceGuardService.checkOutbound(subject, body, attachSummary, null, recipientCount, dual, false);
        if (Boolean.TRUE.equals(guard.get("blocked"))) {
            return "【护栏拦截】" + String.join("；", (java.util.List<String>) guard.get("blocks"))
                    + " 请设置 dualConfirm=true 并再次确认。";
        }

        // 外发前自动脱敏
        String safeBody = complianceGuardService.maskForSend(body);

        if (properties.isWriteConfirmRequired() && !confirm) {
            agentMetrics.recordWriteConfirmBlock();
            String preview = safeBody == null ? "" : (safeBody.length() > 120 ? safeBody.substring(0, 120) + "…" : safeBody);
            if (StringUtils.hasText(attachSummary)) {
                preview = preview + " | 附件：" + attachSummary;
            }
            @SuppressWarnings("unchecked")
            java.util.List<String> warnings = (java.util.List<String>) guard.get("warnings");
            if (warnings != null && !warnings.isEmpty()) {
                preview = preview + " | 合规：" + String.join("；", warnings);
            }
            String hint = "确认发送邮件给 " + to + "，主题「" + subject + "」"
                    + (StringUtils.hasText(attachSummary) ? "，附件 " + attachSummary : "");
            RoundSideEffects.addPending(new PendingWriteAction(
                    "EMAIL", to, subject, preview, "sendEmail", hint, attachSummary));
            return "【需确认】写操作被拦截：请向用户确认收件人、主题与附件后，再以 confirm=true 调用 sendEmail，"
                    + "并原样保留 artifactNos/reportNo。"
                    + "拟发送给「" + to + "」，主题=" + subject
                    + (StringUtils.hasText(attachSummary) ? "，附件=" + attachSummary : "") + "。"
                    + (warnings != null && !warnings.isEmpty() ? " 合规提示：" + String.join("；", warnings) : "");
        }
        if (to == null || to.isBlank()) {
            return "收件人不能为空。";
        }
        if (subject == null || subject.isBlank()) {
            return "邮件主题不能为空。";
        }
        if (safeBody == null || safeBody.isBlank()) {
            return "邮件正文不能为空。";
        }

        String resolvedEmail = to;
        String resolvedName = to;
        if (!to.contains("@")) {
            Optional<Employee> emp = contactDirectoryService.resolve(to);
            if (emp.isEmpty()) {
                return "无法解析收件人「" + to + "」，请直接使用邮箱或先 resolveContact。";
            }
            resolvedEmail = emp.get().email();
            resolvedName = emp.get().name();
        } else if (!to.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            return "邮箱格式不正确：" + to;
        }

        boolean mock = properties.getMail().isMockEnabled();
        String status;
        String auditBody = safeBody + (StringUtils.hasText(attachSummary) ? "\n[附件] " + attachSummary : "");
        try {
            if (mock) {
                status = "MOCK_SENT";
            } else {
                SmtpMailService smtp = smtpMailService.getIfAvailable();
                if (smtp == null) {
                    return "真实邮件已开启，但 SMTP 未配置：请设置环境变量 QQ_MAIL_USER / QQ_MAIL_AUTH_CODE，"
                            + "或填写 application-local.properties（QQ 邮箱授权码）。";
                }
                smtp.send(resolvedEmail, subject, safeBody, bundle.attachments());
                status = "SENT";
            }
        } catch (Exception e) {
            agentAuditService.recordOutbound(
                    "EMAIL", to, resolvedName + "<" + resolvedEmail + ">", subject, auditBody,
                    "FAILED:" + e.getMessage(),
                    RequestContext.sessionId(), RequestContext.requestId(), mock);
            return "邮件发送失败：" + e.getMessage();
        }

        agentAuditService.recordOutbound(
                "EMAIL", to, resolvedName + "<" + resolvedEmail + ">", subject, auditBody, status,
                RequestContext.sessionId(), RequestContext.requestId(), mock);
        notificationService.notifyCurrent("EMAIL", "邮件已发送：" + subject,
                "收件人 " + resolvedName + " <" + resolvedEmail + ">，状态=" + status
                        + (StringUtils.hasText(attachSummary) ? "，附件=" + attachSummary : ""),
                "EMAIL", resolvedEmail);
        return (mock ? "【Mock】" : "")
                + "邮件已发送至 " + resolvedEmail + "（" + resolvedName + "），主题=" + subject
                + "，状态=" + status
                + (StringUtils.hasText(attachSummary) ? "，附件=" + attachSummary : "")
                + "（正文已自动脱敏）";
    }

    /**
     * 解析邮件附件：按产物编号与汇报编号加载二进制内容。
     * <p>核心流程：
     * <ol>
     *   <li>splitIds 拆分 artifactNos，逐个 find 产物并 readAllBytes 构建 MailAttachment</li>
     *   <li>若指定 reportNo，从 OfficeRepository 取 ReportView 的 contentMd 生成 .md 附件</li>
     *   <li>封装 AttachmentBundle（附件列表 + 可读摘要 labels）</li>
     * </ol>
     */
    private AttachmentBundle resolveAttachments(String artifactNos, String reportNo) {
        List<MailAttachment> list = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        for (String no : splitIds(artifactNos)) {
            Optional<ArtifactView> opt = artifactStorageService.find(no);
            if (opt.isEmpty()) {
                throw new IllegalArgumentException("附件产物不存在：" + no + "。请先 generateSalesPptx / generateSalesChartImage 等生成。");
            }
            ArtifactView view = opt.get();
            try {
                Path file = artifactStorageService.resolveFile(view);
                if (!Files.exists(file)) {
                    throw new IllegalArgumentException("附件文件已丢失：" + no);
                }
                byte[] bytes = Files.readAllBytes(file);
                list.add(new MailAttachment(view.fileName(), view.mimeType(), bytes));
                labels.add(view.artifactNo() + "(" + view.fileName() + ")");
            } catch (IllegalArgumentException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalArgumentException("读取附件失败 " + no + "：" + e.getMessage());
            }
        }

        if (StringUtils.hasText(reportNo)) {
            String rn = reportNo.trim();
            Optional<ReportView> opt = officeRepository.findReportByNo(rn);
            if (opt.isEmpty()) {
                throw new IllegalArgumentException("汇报不存在：" + rn + "。请先 generateSalesReport。");
            }
            ReportView report = opt.get();
            String mdName = report.reportNo() + "_" + sanitize(report.title()) + ".md";
            byte[] bytes = (report.contentMd() == null ? "" : report.contentMd()).getBytes(StandardCharsets.UTF_8);
            list.add(new MailAttachment(mdName, "text/markdown; charset=UTF-8", bytes));
            labels.add(report.reportNo() + "(" + mdName + ")");
        }

        return new AttachmentBundle(list, labels);
    }

    private static List<String> splitIds(String raw) {
        if (!StringUtils.hasText(raw)) {
            return List.of();
        }
        return Arrays.stream(raw.split("[,;\\s]+"))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .distinct()
                .collect(Collectors.toList());
    }

    private static String sanitize(String name) {
        if (name == null || name.isBlank()) {
            return "report";
        }
        return name.replaceAll("[\\\\/:*?\"<>|\\s]", "_");
    }

    private record AttachmentBundle(List<MailAttachment> attachments, List<String> labels) {
        String summary() {
            return labels.isEmpty() ? "" : String.join(", ", labels);
        }
    }
}
