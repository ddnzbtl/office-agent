package com.example.officeagent.service;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 场景剧本：一键跑通「季度经营会准备」5 步演示脚本（返回逐步指令，由前端/Agent 执行）。
 */
@Service
public class ScenarioPlaybookService {

    public Map<String, Object> quarterlyBusinessMeeting() {
        List<Map<String, Object>> steps = new ArrayList<>();
        steps.add(step(1, "异常扫描", "先跑本月异常雷达，找出掉量区域与回款风险",
                "扫描本月异常雷达并推送到我的通知"));
        steps.add(step(2, "取数核对", "查全国销售并生成 KPI 卡",
                "查本月全国销售数据"));
        steps.add(step(3, "对比材料", "生成本月 vs 上月对比 PPT",
                "生成本月 vs 上月对比销售 PPT，皮肤 OCEAN"));
        steps.add(step(4, "汇报包", "一键汇报包 + 邮件草稿",
                "一键生成本月全国销售汇报包，皮肤 CORPORATE，邮件草稿发给部门总监"));
        steps.add(step(5, "会议待办", "创建经营会 Action Item",
                "把「跟进掉量区域复盘」分配给李明，优先级高，截止2026-07-30"));

        Map<String, Object> play = new LinkedHashMap<>();
        play.put("id", "quarterly-business-meeting");
        play.put("title", "季度经营会准备");
        play.put("description", "全自动 5 步：雷达 → 取数 → 对比 PPT → 汇报包 → 待办");
        play.put("steps", steps);
        return play;
    }

    public String playbookText() {
        Map<String, Object> p = quarterlyBusinessMeeting();
        StringBuilder sb = new StringBuilder("【场景剧本】").append(p.get("title")).append("\n");
        sb.append(p.get("description")).append("\n");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> steps = (List<Map<String, Object>>) p.get("steps");
        for (Map<String, Object> s : steps) {
            sb.append(s.get("index")).append(". ").append(s.get("name"))
                    .append(" — ").append(s.get("goal")).append("\n   指令：")
                    .append(s.get("prompt")).append("\n");
        }
        sb.append("\n可在 /playbook 一键逐步执行，或让我按顺序调用工具。");
        return sb.toString().trim();
    }

    private static Map<String, Object> step(int i, String name, String goal, String prompt) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("index", i);
        m.put("name", name);
        m.put("goal", goal);
        m.put("prompt", prompt);
        return m;
    }
}
