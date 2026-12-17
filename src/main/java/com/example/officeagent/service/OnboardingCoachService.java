package com.example.officeagent.service;

import com.example.officeagent.service.NotificationService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 新人 Onboarding Agent：按入职第 N 天推任务与测验。
 */
@Service
public class OnboardingCoachService {

    private final NotificationService notificationService;
    private final OfficeTaskService officeTaskService;

    public OnboardingCoachService(NotificationService notificationService,
                                  OfficeTaskService officeTaskService) {
        this.notificationService = notificationService;
        this.officeTaskService = officeTaskService;
    }

    public String planForDay(int dayN, String empNo, boolean createTasks) {
        int day = Math.max(1, Math.min(dayN, 90));
        List<Map<String, String>> items = tasksForDay(day);
        StringBuilder sb = new StringBuilder("【新人 Onboarding · 入职第 ").append(day).append(" 天】\n");
        int i = 1;
        for (Map<String, String> it : items) {
            sb.append(i++).append(". [").append(it.get("type")).append("] ")
                    .append(it.get("title")).append("\n   ").append(it.get("detail")).append("\n");
            if (createTasks && "TASK".equals(it.get("type")) && empNo != null) {
                try {
                    officeTaskService.createTask(it.get("title"), it.get("detail"), empNo, "MEDIUM", null);
                } catch (Exception ignored) {
                }
            }
        }
        if (empNo != null && !empNo.isBlank()) {
            notificationService.notifyUser(empNo, "ONBOARDING",
                    "入职第 " + day + " 天任务", sb.toString(), "ONBOARDING", "D" + day);
        }
        sb.append("\n测验题：").append(quiz(day));
        return sb.toString().trim();
    }

    private List<Map<String, String>> tasksForDay(int day) {
        List<Map<String, String>> list = new ArrayList<>();
        if (day <= 1) {
            list.add(item("TASK", "阅读员工手册与信息安全制度", "完成 knowledgeSearch：信息安全 / 入职须知"));
            list.add(item("QUIZ", "安全意识小测", "勿外传密码、勿随意插 U 盘"));
        } else if (day <= 3) {
            list.add(item("TASK", "熟悉报销与请假流程", "阅读 expense / leave 制度，试起草一张请假审批草稿"));
            list.add(item("TASK", "认识部门同事", "listDepartmentMembers 本部门"));
        } else if (day <= 7) {
            list.add(item("TASK", "完成首周业务跟岗", "跟一名老销售看客户拜访纪要"));
            list.add(item("QUIZ", "报销票据测验", "发票抬头、行程单、超额说明"));
        } else {
            list.add(item("TASK", "独立完成一次销售取数汇报", "querySalesData → generateSalesReport"));
            list.add(item("TASK", "沉淀一条 FAQ 候选", "把本周高频问题提交 FAQ 审核"));
        }
        return list;
    }

    private static Map<String, String> item(String type, String title, String detail) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("type", type);
        m.put("title", title);
        m.put("detail", detail);
        return m;
    }

    private static String quiz(int day) {
        if (day <= 1) return "Q: 公司邮箱密码能否发给 IT 远程协助？A: 否，应通过官方运维通道。";
        if (day <= 7) return "Q: 报销缺少行程单通常会被？A: 驳回补件。";
        return "Q: 业务数字能否凭印象填写汇报？A: 否，必须工具取数。";
    }
}
