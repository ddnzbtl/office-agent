package com.example.officeagent.controller;

import com.example.officeagent.config.OfficeAgentProperties;
import com.example.officeagent.domain.DeptUpsertRequest;
import com.example.officeagent.domain.EmployeeUpsertRequest;
import com.example.officeagent.domain.MailAttachment;
import com.example.officeagent.domain.Models.ArtifactView;
import com.example.officeagent.domain.Models.DashboardStats;
import com.example.officeagent.repository.OfficeRepository;
import com.example.officeagent.service.ArtifactStorageService;
import com.example.officeagent.service.DashboardService;
import com.example.officeagent.service.KnowledgeAdminService;
import com.example.officeagent.service.OrgAdminService;
import com.example.officeagent.service.SmtpMailService;
import com.example.officeagent.util.PiiMasker;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final DashboardService dashboardService;
    private final OfficeAgentProperties properties;
    private final OfficeRepository officeRepository;
    private final KnowledgeAdminService knowledgeAdminService;
    private final ObjectProvider<SmtpMailService> smtpMailService;
    private final ArtifactStorageService artifactStorageService;
    private final OrgAdminService orgAdminService;

    public AdminController(DashboardService dashboardService,
                           OfficeAgentProperties properties,
                           OfficeRepository officeRepository,
                           KnowledgeAdminService knowledgeAdminService,
                           ObjectProvider<SmtpMailService> smtpMailService,
                           ArtifactStorageService artifactStorageService,
                           OrgAdminService orgAdminService) {
        this.dashboardService = dashboardService;
        this.properties = properties;
        this.officeRepository = officeRepository;
        this.knowledgeAdminService = knowledgeAdminService;
        this.smtpMailService = smtpMailService;
        this.artifactStorageService = artifactStorageService;
        this.orgAdminService = orgAdminService;
    }

    @GetMapping("/config")
    public Map<String, Object> config() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("maxToolSteps", properties.getMaxToolSteps());
        map.put("requestTimeoutSeconds", properties.getRequestTimeoutSeconds());
        map.put("writeConfirmRequired", properties.isWriteConfirmRequired());
        map.put("knowledgeMode", properties.getKnowledge().getMode());
        map.put("knowledgeUploadDir", properties.getKnowledge().getUploadDir());
        map.put("feishuMock", properties.getFeishu().isMockEnabled());
        map.put("feishuRealApiReady", properties.getFeishu().isRealApiReady());
        map.put("feishuAppIdConfigured", properties.getFeishu().getAppId() != null && !properties.getFeishu().getAppId().isBlank());
        map.put("mailMock", properties.getMail().isMockEnabled());
        map.put("mailSmtpReady", smtpMailService.getIfAvailable() != null);
        map.put("mailHost", properties.getMail().getHost());
        map.put("mailPort", properties.getMail().getPort());
        map.put("mailFromConfigured", properties.getMail().getFrom() != null && !properties.getMail().getFrom().isBlank()
                || (properties.getMail().getUsername() != null && !properties.getMail().getUsername().isBlank()));
        map.put("auditPersistSteps", properties.getAudit().isPersistSteps());
        map.put("auditMaskPii", properties.getAudit().isMaskPii());
        map.put("seedSalesMonths", properties.getSeed().getSalesMonths());
        map.put("seedOrdersPerMonth", properties.getSeed().getOrdersPerMonth());
        map.put("securityEnabled", properties.getSecurity().isEnabled());
        map.put("milvusHost", properties.getMilvus().getHost() + ":" + properties.getMilvus().getPort());
        return map;
    }

    /**
     * 管理端试发一封 QQ/SMTP 邮件，用于验证授权码与连通性；可选挂 artifactNo 附件。
     */
    @PostMapping("/mail/test")
    public Map<String, Object> testMail(@RequestParam String to,
                                        @RequestParam(defaultValue = "Office Agent 邮件测试") String subject,
                                        @RequestParam(defaultValue = "这是一封来自智能办公 Agent 的测试邮件。") String body,
                                        @RequestParam(required = false) String artifactNo) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("to", to);
        if (properties.getMail().isMockEnabled()) {
            result.put("ok", false);
            result.put("message", "当前为 Mock 模式，请设置 office-agent.mail.mock-enabled=false");
            return result;
        }
        SmtpMailService smtp = smtpMailService.getIfAvailable();
        if (smtp == null) {
            result.put("ok", false);
            result.put("message", "SMTP 未就绪：请配置 QQ_MAIL_USER / QQ_MAIL_AUTH_CODE 或 application-local.properties");
            return result;
        }
        try {
            List<MailAttachment> attachments = List.of();
            if (StringUtils.hasText(artifactNo)) {
                ArtifactView view = artifactStorageService.find(artifactNo.trim())
                        .orElseThrow(() -> new IllegalArgumentException("产物不存在：" + artifactNo));
                byte[] bytes = Files.readAllBytes(artifactStorageService.resolveFile(view));
                attachments = List.of(new MailAttachment(view.fileName(), view.mimeType(), bytes));
                result.put("artifactNo", view.artifactNo());
                result.put("fileName", view.fileName());
            }
            smtp.send(to, subject, body, attachments);
            result.put("ok", true);
            result.put("message", "已发送");
        } catch (Exception e) {
            result.put("ok", false);
            result.put("message", e.getMessage());
        }
        return result;
    }

    @GetMapping("/dashboard")
    public DashboardStats dashboard() {
        return dashboardService.stats();
    }

    @GetMapping("/messages")
    public Object messages(@RequestParam(defaultValue = "50") int limit) {
        return dashboardService.recentMessages(Math.min(limit, 200));
    }

    @GetMapping("/sessions")
    public Object sessions(@RequestParam(defaultValue = "30") int limit) {
        return dashboardService.recentSessions(Math.min(limit, 100));
    }

    @GetMapping("/steps")
    public Object steps(@RequestParam(defaultValue = "50") int limit) {
        return dashboardService.recentSteps(Math.min(limit, 200));
    }

    @GetMapping("/tasks")
    public Object tasks(@RequestParam(defaultValue = "30") int limit) {
        return dashboardService.recentTasks(Math.min(limit, 100));
    }

    @GetMapping("/approvals")
    public Object approvals(@RequestParam(defaultValue = "30") int limit) {
        return dashboardService.recentApprovals(Math.min(limit, 100));
    }

    @GetMapping("/reports")
    public Object reports(@RequestParam(defaultValue = "20") int limit) {
        return dashboardService.recentReports(Math.min(limit, 50));
    }

    @GetMapping("/knowledge/docs")
    public Object knowledgeDocs() {
        return knowledgeAdminService.listDocs();
    }

    @PostMapping("/knowledge/upload")
    public Object uploadKnowledge(@RequestParam("file") MultipartFile file,
                                  @RequestParam(defaultValue = "admin") String uploadedBy) throws Exception {
        return knowledgeAdminService.uploadMarkdown(file, uploadedBy);
    }

    @DeleteMapping("/knowledge/{docKey}")
    public Map<String, Object> deactivateKnowledge(@PathVariable String docKey) {
        return Map.of("docKey", docKey, "ok", knowledgeAdminService.deactivate(docKey));
    }

    @GetMapping(value = "/audit/export", produces = "text/csv")
    public void exportAudit(@RequestParam(defaultValue = "500") int limit,
                            HttpServletResponse response) throws Exception {
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=office-agent-audit.csv");
        List<Map<String, Object>> rows = officeRepository.exportAuditRows(Math.min(limit, 2000));
        try (PrintWriter writer = response.getWriter()) {
            writer.write('\ufeff');
            writer.println("kind,session_id,request_id,name,detail,created_at");
            for (Map<String, Object> row : rows) {
                writer.printf("%s,%s,%s,%s,%s,%s%n",
                        csv(row.get("kind")),
                        csv(row.get("session_id")),
                        csv(row.get("request_id")),
                        csv(row.get("name")),
                        csv(PiiMasker.mask(String.valueOf(row.getOrDefault("detail", "")))),
                        csv(row.get("created_at")));
            }
        }
    }

    private String csv(Object v) {
        String s = v == null ? "" : String.valueOf(v).replace("\"", "\"\"");
        if (s.contains(",") || s.contains("\n") || s.contains("\"")) {
            return "\"" + s + "\"";
        }
        return s;
    }

    @GetMapping("/org/employees")
    public Object employees(@RequestParam(defaultValue = "false") boolean includeInactive) {
        return orgAdminService.listEmployees(includeInactive);
    }

    @GetMapping("/org/employees/{id}")
    public Object employee(@PathVariable long id) {
        return orgAdminService.getEmployee(id);
    }

    @PostMapping("/org/employees")
    public Object createEmployee(@RequestBody EmployeeUpsertRequest request) {
        return orgAdminService.createEmployee(request);
    }

    @PutMapping("/org/employees/{id}")
    public Object updateEmployee(@PathVariable long id, @RequestBody EmployeeUpsertRequest request) {
        return orgAdminService.updateEmployee(id, request);
    }

    @DeleteMapping("/org/employees/{id}")
    public Object deactivateEmployee(@PathVariable long id) {
        return orgAdminService.deactivateEmployee(id);
    }

    @PostMapping("/org/employees/{id}/activate")
    public Object activateEmployee(@PathVariable long id) {
        return orgAdminService.activateEmployee(id);
    }

    @GetMapping("/org/depts")
    public Object depts() {
        return orgAdminService.listDepts();
    }

    @GetMapping("/org/depts/{id}")
    public Object dept(@PathVariable long id) {
        return orgAdminService.getDept(id);
    }

    @PostMapping("/org/depts")
    public Object createDept(@RequestBody DeptUpsertRequest request) {
        return orgAdminService.createDept(request);
    }

    @PutMapping("/org/depts/{id}")
    public Object updateDept(@PathVariable long id, @RequestBody DeptUpsertRequest request) {
        return orgAdminService.updateDept(id, request);
    }

    @GetMapping("/org/products")
    public Object products() {
        return officeRepository.listProducts();
    }
}
