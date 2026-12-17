package com.example.officeagent.tool;

import com.example.officeagent.agent.StepLogContext;
import com.example.officeagent.service.ContactDirectoryService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class ContactDirectoryTool {

    private final ContactDirectoryService contactDirectoryService;

    public ContactDirectoryTool(ContactDirectoryService contactDirectoryService) {
        this.contactDirectoryService = contactDirectoryService;
    }

    /**
     * 解析企业内部联系人（姓名/工号/邮箱/别名 → 标准档案）。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 keyword</li>
     *   <li>委托 ContactDirectoryService.formatResolve 模糊匹配通讯录</li>
     *   <li>返回姓名、部门、邮箱、飞书 open_id 等格式化文本</li>
     * </ol>
     */
    @Tool(description = "解析企业内部联系人。输入姓名、工号、邮箱、职称或「部门总监」「人事」等别名，"
            + "返回标准姓名、部门、邮箱、飞书 open_id。发消息/邮件前应先解析。")
    public String resolveContact(
            @ToolParam(description = "联系人原始称呼，如「张总监」「部门总监」「E1001」「chen.renshi@corp.demo」")
            String keyword) {
        return StepLogContext.run("resolveContact", "keyword=" + keyword,
                () -> contactDirectoryService.formatResolve(keyword));
    }

    /**
     * 按部门名称列出通讯录成员。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 deptName（可空表示全员）</li>
     *   <li>委托 ContactDirectoryService.listDepartment 查询</li>
     *   <li>返回部门成员列表文本，供确认收件人或会议参与人</li>
     * </ol>
     */
    @Tool(description = "按部门名称列出通讯录成员，便于确认收件人或会议参与人。")
    public String listDepartmentMembers(
            @ToolParam(description = "部门名称关键字，如「华东销售部」「人力资源部」，可空表示全员")
            String deptName) {
        return StepLogContext.run("listDepartmentMembers", "dept=" + deptName,
                () -> contactDirectoryService.listDepartment(deptName));
    }
}
