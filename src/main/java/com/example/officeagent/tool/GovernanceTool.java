package com.example.officeagent.tool;

import com.example.officeagent.agent.StepLogContext;
import com.example.officeagent.service.ApprovalFlowDefService;
import com.example.officeagent.service.AuditReplayService;
import com.example.officeagent.service.ComplianceGuardService;
import com.example.officeagent.service.DataScopeService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class GovernanceTool {

    private final ApprovalFlowDefService approvalFlowDefService;
    private final AuditReplayService auditReplayService;
    private final ComplianceGuardService complianceGuardService;
    private final DataScopeService dataScopeService;

    public GovernanceTool(ApprovalFlowDefService approvalFlowDefService,
                          AuditReplayService auditReplayService,
                          ComplianceGuardService complianceGuardService,
                          DataScopeService dataScopeService) {
        this.approvalFlowDefService = approvalFlowDefService;
        this.auditReplayService = auditReplayService;
        this.complianceGuardService = complianceGuardService;
        this.dataScopeService = dataScopeService;
    }

    /**
     * 列出可视化审批流定义。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 包装执行</li>
     *   <li>委托 ApprovalFlowDefService.listText 读取流程定义</li>
     *   <li>返回流程 ID、节点与说明文本（可在 /flow-editor 编辑）</li>
     * </ol>
     */
    @Tool(description = "列出可视化审批流定义；可在 /flow-editor 编辑。")
    public String listApprovalFlows() {
        return StepLogContext.run("listApprovalFlows", "-", approvalFlowDefService::listText);
    }

    /**
     * 按审批流推进到下一节点并返回建议动作。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 flowId 与 currentNodeId</li>
     *   <li>委托 ApprovalFlowDefService.advanceHint 定位下一节点</li>
     *   <li>返回建议审批人与操作提示</li>
     * </ol>
     */
    @Tool(description = "按审批流推进到下一节点，返回建议动作。")
    public String advanceApprovalFlow(
            @ToolParam(description = "流程 ID，如 expense-default") String flowId,
            @ToolParam(description = "当前节点 ID，可空表示从起点") String currentNodeId) {
        return StepLogContext.run("advanceApprovalFlow", "flow=" + flowId,
                () -> approvalFlowDefService.advanceHint(flowId, currentNodeId));
    }

    /**
     * 审计黑匣子回放：按 requestId 回放整轮工具调用与产物。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 requestId</li>
     *   <li>委托 AuditReplayService.replayText 加载审计日志</li>
     *   <li>按时间线格式化工具调用、参数与产物摘要</li>
     * </ol>
     */
    @Tool(description = "审计黑匣子回放：按 requestId 回放整轮工具调用与产物。")
    public String replayAudit(
            @ToolParam(description = "requestId，如 req-xxxx") String requestId) {
        return StepLogContext.run("replayAudit", "rid=" + requestId,
                () -> auditReplayService.replayText(requestId));
    }

    /**
     * 外发合规检查：扫描敏感词/身份证/手机号并给出脱敏预览。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录文本长度</li>
     *   <li>委托 ComplianceGuardService.scanText 执行规则匹配</li>
     *   <li>返回命中项、拦截建议与脱敏预览</li>
     * </ol>
     */
    @Tool(description = "外发合规检查：扫描敏感词/身份证/手机号并给出脱敏预览。")
    public String scanCompliance(
            @ToolParam(description = "待检查文本") String text) {
        return StepLogContext.run("scanCompliance", "len=" + (text == null ? 0 : text.length()),
                () -> complianceGuardService.scanText(text));
    }

    /**
     * 敏感操作护栏预检：超大金额或群发是否需双人确认。
     * <p>核心流程：
     * <ol>
     *   <li>解析 amount 为 BigDecimal、recipientCount 与 dualConfirm 布尔值</li>
     *   <li>经 StepLogContext 记录金额与收件人数</li>
     *   <li>委托 ComplianceGuardService.guardrailStatus 返回拦截/警告/通过状态</li>
     * </ol>
     */
    @Tool(description = "敏感操作护栏预检：超大金额或群发是否需双人确认。")
    public String checkGuardrail(
            @ToolParam(description = "金额，可空") String amount,
            @ToolParam(description = "收件人数") Integer recipientCount,
            @ToolParam(description = "是否已双人确认 true/false") String dualConfirm) {
        BigDecimal amt = null;
        try {
            if (amount != null && !amount.isBlank()) amt = new BigDecimal(amount.trim());
        } catch (Exception ignored) {
        }
        int rc = recipientCount == null ? 1 : recipientCount;
        boolean dual = dualConfirm != null && ("true".equalsIgnoreCase(dualConfirm) || "1".equals(dualConfirm));
        BigDecimal finalAmt = amt;
        return StepLogContext.run("checkGuardrail", "amt=" + amount + ", rc=" + rc,
                () -> complianceGuardService.guardrailStatus(finalAmt, rc, dual));
    }

    /**
     * 查看当前用户销售数据权限沙箱说明。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 包装执行</li>
     *   <li>委托 DataScopeService.scopeHint 读取当前用户可见区域与约束</li>
     *   <li>返回沙箱范围中文说明</li>
     * </ol>
     */
    @Tool(description = "查看当前用户销售数据权限沙箱说明。")
    public String explainDataScope() {
        return StepLogContext.run("explainDataScope", "-", dataScopeService::scopeHint);
    }
}
