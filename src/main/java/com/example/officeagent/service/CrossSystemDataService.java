package com.example.officeagent.service;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 跨系统假数据源：ERP / CRM / 考勤，支撑「企业集成故事」。
 */
@Service
public class CrossSystemDataService {

    public String query(String system, String queryHint) {
        String sys = system == null ? "" : system.trim().toUpperCase();
        return switch (sys) {
            case "ERP", "FINANCE" -> erpReceivables(queryHint);
            case "CRM" -> crmPipeline(queryHint);
            case "ATTENDANCE", "HR" -> attendance(queryHint);
            default -> "支持系统：ERP（应收）、CRM（商机）、ATTENDANCE（考勤）。请指定 system 参数。";
        };
    }

    public Map<String, Object> snapshot() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("erp", Map.of(
                "overdueAmount", 186000,
                "overdueBills", 7,
                "agingBuckets", List.of(
                        Map.of("bucket", "0-30天", "amount", 520000),
                        Map.of("bucket", "31-60天", "amount", 210000),
                        Map.of("bucket", "61-90天", "amount", 98000),
                        Map.of("bucket", ">90天", "amount", 88000)
                )));
        m.put("crm", Map.of(
                "openOpportunities", 24,
                "pipelineAmount", 3200000,
                "winRate", 0.28,
                "topStage", "商务谈判"));
        m.put("attendance", Map.of(
                "todayPresent", 118,
                "lateCount", 6,
                "leaveCount", 4,
                "overtimeHours", 42));
        return m;
    }

    private String erpReceivables(String hint) {
        StringBuilder sb = new StringBuilder("【ERP·应收模拟】来源=MockERP/AR\n");
        sb.append("- 超期应收合计：186,000 元 / 7 笔\n");
        sb.append("- 账龄：0-30天 52万；31-60天 21万；61-90天 9.8万；>90天 8.8万\n");
        sb.append("- 重点客户：星辰科技（超期 62 天）、云海贸易（超期 45 天）\n");
        if (hint != null && !hint.isBlank()) {
            sb.append("- 查询意图：").append(hint).append("\n");
        }
        sb.append("说明：此为演示假数据，用于讲述「Agent 编排跨系统取数」故事。");
        return sb.toString();
    }

    private String crmPipeline(String hint) {
        List<String> deals = List.of(
                "华南·智慧园区一期（80万·商务谈判）",
                "华东·零售数字化（45万·方案）",
                "华北·渠道翻单（30万·赢单概率55%）");
        StringBuilder sb = new StringBuilder("【CRM·商机漏斗模拟】来源=MockCRM\n");
        sb.append("- 在途商机：24 个 / 管道金额 320 万 / 赢单率 28%\n");
        for (String d : deals) {
            sb.append("- ").append(d).append("\n");
        }
        if (hint != null && hint.contains("华东")) {
            sb.append("筛选华东后管道约 45 万（演示过滤）。\n");
        }
        return sb.toString().trim();
    }

    private String attendance(String hint) {
        int present = 110 + ThreadLocalRandom.current().nextInt(15);
        return "【考勤系统模拟】来源=MockAttendance\n"
                + "- 今日出勤 " + present + " 人，迟到 6，请假 4，加班 42 小时\n"
                + "- 销售部出勤率 96%\n"
                + (hint == null ? "" : "- 查询：" + hint + "\n")
                + "可用于「人效=销售额/出勤人数」联合分析（需与销售库关联）。";
    }

    public List<Map<String, Object>> demoRows(String system) {
        List<Map<String, Object>> rows = new ArrayList<>();
        Map<String, Object> snap = snapshot();
        Object part = snap.get(system == null ? "erp" : system.toLowerCase());
        if (part instanceof Map<?, ?> map) {
            map.forEach((k, v) -> {
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("key", k);
                r.put("value", v);
                rows.add(r);
            });
        }
        return rows;
    }
}
