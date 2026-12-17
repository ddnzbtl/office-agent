package com.example.officeagent.tool;

import com.example.officeagent.agent.StepLogContext;
import com.example.officeagent.service.ApprovalWorkflowService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class ApprovalTool {

    private final ApprovalWorkflowService approvalWorkflowService;

    public ApprovalTool(ApprovalWorkflowService approvalWorkflowService) {
        this.approvalWorkflowService = approvalWorkflowService;
    }

    /**
     * 提交企业审批草稿（仅创建 PENDING 单据，不过账）。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 bizType、title、amount</li>
     *   <li>委托 ApprovalWorkflowService.submitDraft 校验类型与金额、解析审批人</li>
     *   <li>写入 PENDING 审批单并返回单号摘要</li>
     * </ol>
     */
    @Tool(description = "提交企业审批草稿（请假 LEAVE / 报销 EXPENSE / 采购 PROCUREMENT）。"
            + "仅创建 PENDING 单据，不自动财务过账；审批人可用姓名，空则按类型默认路由人事/财务。"
            + "涉及金额的类型必须填写 amount。")
    public String submitApprovalDraft(
            @ToolParam(description = "业务类型：LEAVE / EXPENSE / PROCUREMENT") String bizType,
            @ToolParam(description = "审批标题，如「7月北京出差报销」") String title,
            @ToolParam(description = "金额字符串，报销/采购必填，如 1280.50") String amount,
            @ToolParam(description = "事由与明细") String detail,
            @ToolParam(description = "审批人姓名或工号，可空") String approver) {
        String params = "bizType=" + bizType + ", title=" + title + ", amount=" + amount;
        return StepLogContext.run("submitApprovalDraft", params,
                () -> approvalWorkflowService.submitDraft(bizType, title, amount, detail, approver));
    }

    /**
     * 查询审批单列表。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 status 过滤条件</li>
     *   <li>委托 ApprovalWorkflowService.listPending 查询（默认 PENDING）</li>
     *   <li>返回审批单摘要列表</li>
     * </ol>
     */
    @Tool(description = "查询审批单列表，默认 PENDING。")
    public String listApprovals(
            @ToolParam(description = "状态 PENDING/APPROVED/REJECTED/ALL，可空") String status) {
        return StepLogContext.run("listApprovals", "status=" + status,
                () -> approvalWorkflowService.listPending(status));
    }

    /**
     * 处理审批单：通过或驳回。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 approvalId 与 decision</li>
     *   <li>委托 ApprovalWorkflowService.decide 更新状态并写入备注</li>
     *   <li>返回处理结果（演示环境不触发真实过账）</li>
     * </ol>
     */
    @Tool(description = "处理审批单：通过或驳回。decision=APPROVE 或 REJECT。演示环境不触发真实过账。")
    public String decideApproval(
            @ToolParam(description = "审批单 ID") long approvalId,
            @ToolParam(description = "APPROVE 或 REJECT") String decision,
            @ToolParam(description = "备注，可空") String comment) {
        String params = "id=" + approvalId + ", decision=" + decision;
        return StepLogContext.run("decideApproval", params,
                () -> approvalWorkflowService.decide(approvalId, decision, comment));
    }
}
