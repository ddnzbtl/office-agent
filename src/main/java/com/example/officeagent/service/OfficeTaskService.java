package com.example.officeagent.service;

import com.example.officeagent.agent.RequestContext;
import com.example.officeagent.domain.Models.Employee;
import com.example.officeagent.domain.Models.OfficeTaskView;
import com.example.officeagent.repository.OfficeRepository;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
public class OfficeTaskService {

    private final OfficeRepository repository;
    private final ContactDirectoryService contactDirectoryService;
    private final NotificationService notificationService;

    public OfficeTaskService(OfficeRepository repository,
                             ContactDirectoryService contactDirectoryService,
                             NotificationService notificationService) {
        this.repository = repository;
        this.contactDirectoryService = contactDirectoryService;
        this.notificationService = notificationService;
    }

    public String createTask(String title, String description, String assignee,
                             String priority, String dueDate) {
        if (!StringUtils.hasText(title)) {
            return "待办标题不能为空。";
        }
        Optional<Employee> target = resolveAssignee(assignee);
        if (target.isEmpty()) {
            return "无法解析执行人「" + assignee + "」，请先 resolveContact 或使用姓名/工号。";
        }
        LocalDate due = null;
        if (StringUtils.hasText(dueDate)) {
            try {
                due = LocalDate.parse(dueDate.trim());
            } catch (Exception e) {
                return "截止日期格式错误，请使用 yyyy-MM-dd。";
            }
        }
        String creator = RequestContext.userEmpNo();
        long id = repository.insertOfficeTask(
                title.trim(),
                description,
                target.get().empNo(),
                creator,
                normalizePriority(priority),
                due,
                RequestContext.sessionId(),
                RequestContext.requestId()
        );
        notificationService.notifyUser(target.get().empNo(), "TASK",
                "新待办：" + title.trim(),
                "优先级=" + normalizePriority(priority) + (due == null ? "" : "，截止=" + due),
                "TASK", String.valueOf(id));
        return "已创建待办 #" + id + "：「" + title.trim() + "」→ "
                + target.get().name() + "（" + target.get().empNo() + "）"
                + "，优先级=" + normalizePriority(priority)
                + (due == null ? "" : "，截止=" + due)
                + "。可在管理后台查看。";
    }

    public String listTasks(String assignee, String status) {
        String empNo = null;
        if (StringUtils.hasText(assignee)) {
            Optional<Employee> emp = resolveAssignee(assignee);
            if (emp.isEmpty()) {
                return "无法解析执行人「" + assignee + "」。";
            }
            empNo = emp.get().empNo();
        }
        List<OfficeTaskView> tasks = repository.listOfficeTasks(empNo, status, 20);
        if (tasks.isEmpty()) {
            return "未找到符合条件的待办。";
        }
        StringBuilder sb = new StringBuilder("【待办列表】共 ").append(tasks.size()).append(" 条\n");
        for (OfficeTaskView t : tasks) {
            sb.append("- #").append(t.id())
                    .append(" [").append(t.status()).append("/").append(t.priority()).append("] ")
                    .append(t.title())
                    .append(" → ").append(t.assigneeName() == null ? t.assigneeEmpNo() : t.assigneeName());
            if (t.dueDate() != null) {
                sb.append("，截止 ").append(t.dueDate());
            }
            sb.append("\n");
        }
        return sb.toString().trim();
    }

    public String completeTask(long taskId) {
        if (taskId <= 0) {
            return "无效的待办 ID。";
        }
        boolean ok = repository.updateOfficeTaskStatus(taskId, "DONE");
        return ok ? "待办 #" + taskId + " 已标记完成。" : "未找到待办 #" + taskId + "。";
    }

    private Optional<Employee> resolveAssignee(String assignee) {
        if (!StringUtils.hasText(assignee)) {
            return repository.findEmployeeByEmpNo(RequestContext.userEmpNo());
        }
        String key = assignee.trim();
        Optional<Employee> byNo = repository.findEmployeeByEmpNo(key);
        if (byNo.isPresent()) {
            return byNo;
        }
        return contactDirectoryService.resolve(key);
    }

    private String normalizePriority(String priority) {
        if (!StringUtils.hasText(priority)) {
            return "MEDIUM";
        }
        String p = priority.trim().toUpperCase();
        return switch (p) {
            case "HIGH", "紧急", "高" -> "HIGH";
            case "LOW", "低" -> "LOW";
            default -> "MEDIUM";
        };
    }
}
