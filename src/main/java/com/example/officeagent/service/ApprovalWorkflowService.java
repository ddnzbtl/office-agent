package com.example.officeagent.service;

import com.example.officeagent.agent.RequestContext;
import com.example.officeagent.domain.Models.ApprovalView;
import com.example.officeagent.domain.Models.Employee;
import com.example.officeagent.repository.OfficeRepository;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 企业审批「起草」能力：Agent 可代填草稿并落库，真正过账仍需人工审批（贴近生产边界）。
 */
@Service
public class ApprovalWorkflowService {

    private static final Set<String> BIZ_TYPES = Set.of("LEAVE", "EXPENSE", "PROCUREMENT");

    private final OfficeRepository repository;
    private final ContactDirectoryService contactDirectoryService;

    public ApprovalWorkflowService(OfficeRepository repository,
                                   ContactDirectoryService contactDirectoryService) {
        this.repository = repository;
        this.contactDirectoryService = contactDirectoryService;
    }

    /**
     * 提交审批草稿并落库，状态为 PENDING，不自动过账。
     * <p>核心流程：
     * <ol>
     *   <li>校验 bizType（LEAVE/EXPENSE/PROCUREMENT）、title、金额等业务规则</li>
     *   <li>解析审批人工号，未指定则按类型默认路由（请假→人事，报销/采购→财务）</li>
     *   <li>insertApproval 落库并返回草稿摘要</li>
     * </ol>
     */
    public String submitDraft(String bizType, String title, String amountText,
                              String detail, String approver) {
        String type = normalizeBizType(bizType);
        if (type == null) {
            return "业务类型无效，仅支持：LEAVE（请假）/ EXPENSE（报销）/ PROCUREMENT（采购）。";
        }
        if (!StringUtils.hasText(title)) {
            return "审批标题不能为空。";
        }
        BigDecimal amount = null;
        if (StringUtils.hasText(amountText)) {
            try {
                amount = new BigDecimal(amountText.trim().replace(",", ""));
                if (amount.signum() < 0) {
                    return "金额不能为负数。";
                }
            } catch (Exception e) {
                return "金额格式不正确：" + amountText;
            }
        }
        if ("EXPENSE".equals(type) || "PROCUREMENT".equals(type)) {
            if (amount == null) {
                return type + " 类审批必须填写金额。";
            }
        }

        String applicant = StringUtils.hasText(RequestContext.userEmpNo())
                ? RequestContext.userEmpNo() : "E0001";
        String approverEmpNo = null;
        if (StringUtils.hasText(approver)) {
            Optional<Employee> emp = contactDirectoryService.resolve(approver.trim());
            if (emp.isEmpty()) {
                emp = repository.findEmployeeByEmpNo(approver.trim());
            }
            if (emp.isEmpty()) {
                return "无法解析审批人「" + approver + "」，请使用姓名或工号。";
            }
            approverEmpNo = emp.get().empNo();
        } else {
            // 默认路由：请假→人事，报销/采购→财务
            Optional<Employee> def = "LEAVE".equals(type)
                    ? contactDirectoryService.resolve("人事")
                    : contactDirectoryService.resolve("财务");
            approverEmpNo = def.map(Employee::empNo).orElse(null);
        }

        long id = repository.insertApproval(
                type, title.trim(), amount, detail, applicant, approverEmpNo,
                RequestContext.sessionId(), RequestContext.requestId());

        StringBuilder sb = new StringBuilder();
        sb.append("已提交审批草稿 #").append(id)
                .append("，类型=").append(type)
                .append("，标题=").append(title.trim())
                .append("，申请人=").append(applicant);
        if (amount != null) {
            sb.append("，金额=").append(amount);
        }
        if (approverEmpNo != null) {
            sb.append("，审批人=").append(approverEmpNo);
        }
        sb.append("。状态=PENDING（演示环境不自动过账，主管可在后台或通过 decideApproval 处理）。");
        return sb.toString();
    }

    /**
     * 列出指定状态的审批单列表（默认 PENDING）。
     * <p>核心流程：
     * <ol>
     *   <li>解析 status 参数，默认 PENDING</li>
     *   <li>repository.listApprovals 取最近 20 条</li>
     *   <li>格式化 id、类型、标题、申请人、金额、审批人</li>
     * </ol>
     */
    public String listPending(String status) {
        String st = StringUtils.hasText(status) ? status : "PENDING";
        List<ApprovalView> list = repository.listApprovals(st, 20);
        if (list.isEmpty()) {
            return "暂无 " + st + " 状态的审批单。";
        }
        StringBuilder sb = new StringBuilder("【审批列表】状态=").append(st).append("，共 ")
                .append(list.size()).append(" 条\n");
        for (ApprovalView a : list) {
            sb.append("- #").append(a.id())
                    .append(" [").append(a.bizType()).append("] ")
                    .append(a.title())
                    .append(" / 申请人=").append(a.applicantName() == null ? a.applicantEmpNo() : a.applicantName());
            if (a.amount() != null) {
                sb.append(" / 金额=").append(a.amount());
            }
            sb.append(" / 审批人=")
                    .append(a.approverName() == null ? a.approverEmpNo() : a.approverName())
                    .append("\n");
        }
        return sb.toString().trim();
    }

    /**
     * 对 PENDING 审批单执行通过或驳回决策。
     * <p>核心流程：
     * <ol>
     *   <li>校验 approvalId，查询审批单并确认状态为 PENDING</li>
     *   <li>解析 decision 为 APPROVED 或 REJECTED</li>
     *   <li>updateApprovalStatus 更新状态并返回处理结果</li>
     * </ol>
     */
    public String decide(long approvalId, String decision, String comment) {
        if (approvalId <= 0) {
            return "无效的审批单号。";
        }
        Optional<ApprovalView> opt = repository.findApproval(approvalId);
        if (opt.isEmpty()) {
            return "未找到审批单 #" + approvalId + "。";
        }
        ApprovalView a = opt.get();
        if (!"PENDING".equalsIgnoreCase(a.status())) {
            return "审批单 #" + approvalId + " 当前状态为 " + a.status() + "，不可重复处理。";
        }
        String d = decision == null ? "" : decision.trim().toUpperCase();
        String status;
        if (d.contains("APPROVE") || d.contains("通过") || "YES".equals(d) || "Y".equals(d)) {
            status = "APPROVED";
        } else if (d.contains("REJECT") || d.contains("驳回") || d.contains("拒绝") || "NO".equals(d)) {
            status = "REJECTED";
        } else {
            return "decision 仅支持 APPROVE（通过）或 REJECT（驳回）。";
        }
        repository.updateApprovalStatus(approvalId, status);
        return "审批单 #" + approvalId + " 已" + ("APPROVED".equals(status) ? "通过" : "驳回")
                + "。" + (StringUtils.hasText(comment) ? "备注：" + comment : "")
                + "（演示：不触发真实财务过账。）";
    }

    private String normalizeBizType(String bizType) {
        if (!StringUtils.hasText(bizType)) {
            return null;
        }
        String t = bizType.trim().toUpperCase();
        if (t.contains("假") || t.equals("LEAVE")) {
            return "LEAVE";
        }
        if (t.contains("报销") || t.equals("EXPENSE")) {
            return "EXPENSE";
        }
        if (t.contains("采购") || t.equals("PROCUREMENT")) {
            return "PROCUREMENT";
        }
        return BIZ_TYPES.contains(t) ? t : null;
    }
}
