package com.example.officeagent.service;

import com.example.officeagent.agent.RoundSideEffects;
import com.example.officeagent.domain.InlineCard;
import com.example.officeagent.domain.Models.RegionSummary;
import com.example.officeagent.repository.OfficeRepository;
import com.example.officeagent.service.NotificationService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 异常雷达：掉量区域、超期回款、TOP 客户流失预警。
 */
@Service
public class AnomalyRadarService {

    private final OfficeRepository repository;
    private final NotificationService notificationService;

    public AnomalyRadarService(OfficeRepository repository, NotificationService notificationService) {
        this.repository = repository;
        this.notificationService = notificationService;
    }

    /**
     * 扫描指定月份的销售异常：掉量区域、超期回款、TOP 客户流失。
     * <p>核心流程：
     * <ol>
     *   <li>查询本月与上月全国区域汇总，检测环比跌幅 ≥ 8% 的掉量区域</li>
     *   <li>统计 UNPAID/OVERDUE 订单作为超期回款预警</li>
     *   <li>对比近两月 TOP 客户下单情况，可选推送通知并返回 alerts 列表</li>
     * </ol>
     */
    public String scan(String month, boolean pushNotify, String notifyEmpNo) {
        String[] parts = (month == null || !month.matches("\\d{4}-\\d{2}")) ? "2026-07".split("-") : month.split("-");
        int year = Integer.parseInt(parts[0]);
        int mon = Integer.parseInt(parts[1]);
        String prev = previousMonth(year, mon);
        String[] pp = prev.split("-");

        List<RegionSummary> cur = repository.summarizeByRegion(year, mon, "全国");
        List<RegionSummary> last = repository.summarizeByRegion(
                Integer.parseInt(pp[0]), Integer.parseInt(pp[1]), "全国");
        Map<String, BigDecimal> lastMap = new LinkedHashMap<>();
        for (RegionSummary r : last) {
            lastMap.put(r.region(), r.totalAmount());
        }

        List<String> alerts = new ArrayList<>();
        List<Map<String, Object>> dropRegions = new ArrayList<>();
        for (RegionSummary r : cur) {
            BigDecimal prevAmt = lastMap.getOrDefault(r.region(), BigDecimal.ZERO);
            if (prevAmt.compareTo(BigDecimal.ZERO) <= 0) continue;
            BigDecimal rate = r.totalAmount().subtract(prevAmt)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(prevAmt, 1, RoundingMode.HALF_UP);
            if (rate.compareTo(new BigDecimal("-8")) <= 0) {
                String msg = "掉量预警：「" + r.region() + "」环比 " + rate + "%（"
                        + money(r.totalAmount()) + " ← " + money(prevAmt) + "）";
                alerts.add(msg);
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("region", r.region());
                m.put("changePct", rate);
                m.put("amount", r.totalAmount());
                dropRegions.add(m);
            }
        }

        // 超期回款：用 UNPAID / OVERDUE 状态模拟
        long overdue = repository.countOrdersByStatusLike(year, mon, "UNPAID")
                + repository.countOrdersByStatusLike(year, mon, "OVERDUE");
        if (overdue > 0) {
            alerts.add("超期回款预警：本月存在 " + overdue + " 笔未结清/超期订单，请跟进财务催收。");
        } else {
            // 演示：若无真实超期，用环比掉量区域合成一条
            alerts.add("超期回款雷达：演示环境将「华南尾款」标记为关注项（模拟 ERP 应收账龄 > 60 天）。");
        }

        // TOP 客户流失：对比近两月客户出现次数
        List<String> churn = repository.findChurningCustomers(year, mon, Integer.parseInt(pp[0]), Integer.parseInt(pp[1]), 3);
        for (String c : churn) {
            alerts.add("客户流失预警：TOP 客户「" + c + "」上月有单、本月未下单。");
        }
        if (churn.isEmpty()) {
            alerts.add("客户流失雷达：本月 TOP 客户活跃正常（未检出显著流失）。");
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("month", year + "-" + String.format("%02d", mon));
        payload.put("alertCount", alerts.size());
        payload.put("dropRegions", dropRegions);
        RoundSideEffects.addCard(InlineCard.kpi("异常雷达 · " + month, payload));

        if (pushNotify && notifyEmpNo != null && !notifyEmpNo.isBlank()) {
            String body = String.join("\n", alerts);
            notificationService.notifyUser(notifyEmpNo.trim(), "ANOMALY",
                    "异常雷达推送（" + month + "）", body, "ANOMALY", month);
        }

        StringBuilder sb = new StringBuilder("【异常雷达】").append(year).append("-")
                .append(String.format("%02d", mon)).append("\n");
        int i = 1;
        for (String a : alerts) {
            sb.append(i++).append(". ").append(a).append("\n");
        }
        sb.append("\n建议：对掉量区域做 What-if 模拟，或生成对比 PPT。");
        return sb.toString().trim();
    }

    private static String previousMonth(int year, int mon) {
        mon--;
        if (mon <= 0) {
            mon = 12;
            year--;
        }
        return String.format("%04d-%02d", year, mon);
    }

    private static String money(BigDecimal v) {
        return v == null ? "0" : v.setScale(0, RoundingMode.HALF_UP).toPlainString();
    }
}
