package com.example.officeagent.tool;

import com.example.officeagent.agent.StepLogContext;
import com.example.officeagent.service.OfficeTaskService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class OfficeTaskTool {

    private final OfficeTaskService officeTaskService;

    public OfficeTaskTool(OfficeTaskService officeTaskService) {
        this.officeTaskService = officeTaskService;
    }

    /**
     * 创建办公待办任务并指派执行人。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 title、assignee 等参数</li>
     *   <li>委托 OfficeTaskService.createTask 解析执行人、优先级与截止日期</li>
     *   <li>落库后返回任务 ID 与创建摘要</li>
     * </ol>
     */
    @Tool(description = "创建办公待办任务。适用于会议跟进、催办、Action Item 落库。"
            + "执行人可用姓名/工号/别名；优先级 HIGH/MEDIUM/LOW。")
    public String createOfficeTask(
            @ToolParam(description = "待办标题") String title,
            @ToolParam(description = "待办说明，可空") String description,
            @ToolParam(description = "执行人姓名或工号，空则指派给当前用户") String assignee,
            @ToolParam(description = "优先级：HIGH/MEDIUM/LOW，可空") String priority,
            @ToolParam(description = "截止日期 yyyy-MM-dd，可空") String dueDate) {
        String params = "title=" + title + ", assignee=" + assignee;
        return StepLogContext.run("createOfficeTask", params,
                () -> officeTaskService.createTask(title, description, assignee, priority, dueDate));
    }

    /**
     * 查询待办列表（按执行人/状态过滤）。
     * <p>核心流程：
     * <ol>
     *   <li>status 为空时默认 OPEN</li>
     *   <li>经 StepLogContext 记录过滤条件并调用 OfficeTaskService.listTasks</li>
     *   <li>返回待办条目中文列表</li>
     * </ol>
     */
    @Tool(description = "查询待办列表。可按执行人、状态（OPEN/DONE/ALL）过滤。")
    public String listOfficeTasks(
            @ToolParam(description = "执行人姓名或工号，可空表示全部") String assignee,
            @ToolParam(description = "状态 OPEN/DONE/ALL，默认 OPEN") String status) {
        String params = "assignee=" + assignee + ", status=" + status;
        return StepLogContext.run("listOfficeTasks", params,
                () -> officeTaskService.listTasks(assignee, status == null || status.isBlank() ? "OPEN" : status));
    }

    /**
     * 将指定待办标记为完成。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 taskId</li>
     *   <li>委托 OfficeTaskService.completeTask 更新状态为 DONE</li>
     *   <li>返回完成结果或任务不存在提示</li>
     * </ol>
     */
    @Tool(description = "将指定待办标记为完成。")
    public String completeOfficeTask(
            @ToolParam(description = "待办 ID") long taskId) {
        return StepLogContext.run("completeOfficeTask", "taskId=" + taskId,
                () -> officeTaskService.completeTask(taskId));
    }
}
