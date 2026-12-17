package com.example.officeagent.tool;

import com.example.officeagent.agent.RequestContext;
import com.example.officeagent.agent.StepLogContext;
import com.example.officeagent.domain.SessionWorkspace;
import com.example.officeagent.service.SessionWorkspaceService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class WorkspaceTool {

    private final SessionWorkspaceService workspaceService;

    public WorkspaceTool(SessionWorkspaceService workspaceService) {
        this.workspaceService = workspaceService;
    }

    /**
     * 设置或更新当前会话工作区上下文（主题/月份/区域/客户）。
     * <p>核心流程：
     * <ol>
     *   <li>从 RequestContext 读取 sessionId</li>
     *   <li>经 StepLogContext 记录 topic 等字段并调用 SessionWorkspaceService.update</li>
     *   <li>返回 toPromptBlock 格式化后的工作区摘要，供后续轮次沿用</li>
     * </ol>
     */
    @Tool(description = "设置或更新当前会话工作区上下文（主题/月份/区域/客户），后续轮次取数与生成材料优先沿用。"
            + "适合「固定本月销售主题」「围绕某客户讨论」。传空字符串可清空对应字段。")
    public String setSessionWorkspace(
            @ToolParam(description = "主题，如 本月销售 / 客户跟进") String topic,
            @ToolParam(description = "焦点月份 yyyy-MM") String focusMonth,
            @ToolParam(description = "焦点区域") String focusRegion,
            @ToolParam(description = "焦点客户名") String focusCustomer,
            @ToolParam(description = "备注") String notes) {
        String sid = RequestContext.sessionId();
        return StepLogContext.run("setSessionWorkspace", "topic=" + topic,
                () -> {
                    SessionWorkspace ws = workspaceService.update(sid, topic, focusMonth, focusRegion, focusCustomer, notes);
                    return "工作区已更新：" + ws.toPromptBlock();
                });
    }

    /**
     * 查看当前会话工作区上下文。
     * <p>核心流程：
     * <ol>
     *   <li>从 RequestContext 读取 sessionId</li>
     *   <li>经 StepLogContext 记录 session 并调用 SessionWorkspaceService.get</li>
     *   <li>无焦点时提示未设置，否则返回 toPromptBlock 摘要</li>
     * </ol>
     */
    @Tool(description = "查看当前会话工作区上下文。")
    public String getSessionWorkspace() {
        String sid = RequestContext.sessionId();
        return StepLogContext.run("getSessionWorkspace", "session=" + sid, () -> {
            SessionWorkspace ws = workspaceService.get(sid);
            if (!ws.hasFocus()) {
                return "当前会话尚未设置工作区。可用 setSessionWorkspace 固定主题。";
            }
            return ws.toPromptBlock();
        });
    }

    /**
     * 清空当前会话工作区。
     * <p>核心流程：
     * <ol>
     *   <li>从 RequestContext 读取 sessionId</li>
     *   <li>经 StepLogContext 记录 session 并调用 SessionWorkspaceService.clear</li>
     *   <li>返回清空确认文本</li>
     * </ol>
     */
    @Tool(description = "清空当前会话工作区。")
    public String clearSessionWorkspace() {
        String sid = RequestContext.sessionId();
        return StepLogContext.run("clearSessionWorkspace", "session=" + sid, () -> {
            workspaceService.clear(sid);
            return "工作区已清空。";
        });
    }
}
