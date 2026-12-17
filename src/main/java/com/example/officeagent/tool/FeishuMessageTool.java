package com.example.officeagent.tool;

import com.example.officeagent.agent.RequestContext;
import com.example.officeagent.agent.RoundSideEffects;
import com.example.officeagent.agent.StepLogContext;
import com.example.officeagent.config.OfficeAgentProperties;
import com.example.officeagent.domain.Models.Employee;
import com.example.officeagent.domain.PendingWriteAction;
import com.example.officeagent.integration.feishu.FeishuOpenApiClient;
import com.example.officeagent.service.AgentAuditService;
import com.example.officeagent.service.AgentMetrics;
import com.example.officeagent.service.ContactDirectoryService;
import com.example.officeagent.service.NotificationService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class FeishuMessageTool {

    private final OfficeAgentProperties properties;
    private final ContactDirectoryService contactDirectoryService;
    private final AgentAuditService agentAuditService;
    private final FeishuOpenApiClient feishuOpenApiClient;
    private final NotificationService notificationService;
    private final AgentMetrics agentMetrics;

    public FeishuMessageTool(OfficeAgentProperties properties,
                             ContactDirectoryService contactDirectoryService,
                             AgentAuditService agentAuditService,
                             FeishuOpenApiClient feishuOpenApiClient,
                             NotificationService notificationService,
                             AgentMetrics agentMetrics) {
        this.properties = properties;
        this.contactDirectoryService = contactDirectoryService;
        this.agentAuditService = agentAuditService;
        this.feishuOpenApiClient = feishuOpenApiClient;
        this.notificationService = notificationService;
        this.agentMetrics = agentMetrics;
    }

    /**
     * 通过飞书向同事发送文本消息（含二次确认与 Mock 分支）。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录收件人、confirm 与正文长度</li>
     *   <li>委托 doSend 执行确认拦截、通讯录解析与实际发送</li>
     *   <li>返回发送结果或需用户确认的拦截提示</li>
     * </ol>
     */
    @Tool(description = "通过飞书给同事发送文本消息。收件人可用姓名/别名；内部会解析通讯录。"
            + "当 write-confirm-required=true 时，必须传 confirm=true 才会真正发送（二次确认，防误触）。"
            + "mock-enabled=false 且配置 app-id/secret 时走飞书开放平台真实发送。")
    public String sendFeishuMessage(
            @ToolParam(description = "收件人，如「张总监」「部门总监」") String receiver,
            @ToolParam(description = "消息正文") String content,
            @ToolParam(description = "二次确认：true 才发送；用户已明确要求发送时可传 true") boolean confirm) {
        String params = "receiver=" + receiver + ", confirm=" + confirm
                + ", len=" + (content == null ? 0 : content.length());
        return StepLogContext.run("sendFeishuMessage", params, () -> doSend(receiver, content, confirm));
    }

    /**
     * 飞书消息发送核心实现（确认门控 → 解析 → 发送 → 审计）。
     * <p>核心流程：
     * <ol>
     *   <li>write-confirm-required 且 confirm=false 时登记 PendingWriteAction 并拦截</li>
     *   <li>校验收件人与正文，经 ContactDirectoryService 解析 open_id</li>
     *   <li>真实 API 或 Mock 发送，recordOutbound 审计并 notifyCurrent 通知</li>
     * </ol>
     */
    private String doSend(String receiver, String content, boolean confirm) {
        if (properties.isWriteConfirmRequired() && !confirm) {
            agentMetrics.recordWriteConfirmBlock();
            String preview = content == null ? "" : (content.length() > 120 ? content.substring(0, 120) + "…" : content);
            RoundSideEffects.addPending(new PendingWriteAction(
                    "FEISHU", receiver, null, preview, "sendFeishuMessage",
                    "确认飞书发送给 " + receiver));
            return "【需确认】写操作被拦截：请向用户确认收件人与正文后，再以 confirm=true 调用 sendFeishuMessage。"
                    + "拟发送给「" + receiver + "」，正文长度="
                    + (content == null ? 0 : content.length()) + " 字。";
        }
        if (receiver == null || receiver.isBlank()) {
            return "收件人不能为空，已取消发送。";
        }
        if (content == null || content.isBlank()) {
            return "消息内容为空，已取消发送。";
        }
        Optional<Employee> emp = contactDirectoryService.resolve(receiver);
        if (emp.isEmpty()) {
            return "无法解析收件人「" + receiver + "」，请先调用 resolveContact 或 listDepartmentMembers。";
        }
        Employee target = emp.get();
        boolean real = feishuOpenApiClient.isRealApiReady();
        String messageId;
        String status;
        try {
            if (real) {
                messageId = feishuOpenApiClient.sendTextMessage(target.feishuOpenId(), content);
                status = "SENT";
            } else {
                messageId = "mock_msg_" + System.currentTimeMillis();
                status = "MOCK_SENT";
            }
        } catch (Exception e) {
            agentAuditService.recordOutbound(
                    "FEISHU", receiver, target.name() + "<" + target.feishuOpenId() + ">",
                    null, content, "FAILED:" + e.getMessage(),
                    RequestContext.sessionId(), RequestContext.requestId(), !real);
            return "飞书发送失败：" + e.getMessage();
        }

        agentAuditService.recordOutbound(
                "FEISHU", receiver, target.name() + "<" + target.feishuOpenId() + ">",
                null, content, status,
                RequestContext.sessionId(), RequestContext.requestId(), !real);
        notificationService.notifyCurrent("FEISHU", "飞书消息已发送：" + target.name(),
                "open_id=" + target.feishuOpenId() + "，message_id=" + messageId + "，状态=" + status,
                "FEISHU", messageId);
        return (real ? "" : "【Mock】")
                + "飞书消息已发送给 " + target.name() + "（" + target.title() + " / " + target.deptName() + "），"
                + "open_id=" + target.feishuOpenId() + "，message_id=" + messageId
                + "，内容长度=" + content.length() + " 字。";
    }
}
