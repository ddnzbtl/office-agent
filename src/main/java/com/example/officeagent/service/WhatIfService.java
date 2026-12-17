package com.example.officeagent.service;

import com.example.officeagent.domain.Models.MonthTrend;
import com.example.officeagent.domain.Models.RegionSummary;
import com.example.officeagent.repository.OfficeRepository;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What-if 模拟：区域涨跌对全年的影响。
 */
@Service
public class WhatIfService {

    private final OfficeRepository repository;

    public WhatIfService(OfficeRepository repository) {
        this.repository = repository;
    }

    /**
     * 模拟指定区域涨跌对当月与全年的销售额影响。
     * <p>核心流程：
     * <ol>
     *   <li>取基准月全国区域汇总，计算目标区域基准金额</li>
     *   <li>按 deltaPct 调整区域金额，重算当月总额与差额</li>
     *   <li>基于近 6 月均值外推全年影响，生成 series 与 narrative 叙述</li>
     * </ol>
     *
     * @param region 华东/华北/华南
     * @param deltaPct 涨跌百分比，如 10 表示 +10%
     * @param baseMonth 基准月 yyyy-MM
     */
    public Map<String, Object> simulate(String region, double deltaPct, String baseMonth) {
        String regionKey = StringUtils.hasText(region) ? region.trim() : "华东";
        String month = (baseMonth != null && baseMonth.matches("\\d{4}-\\d{2}")) ? baseMonth : "2026-07";
        String[] p = month.split("-");
        int year = Integer.parseInt(p[0]);
        int mon = Integer.parseInt(p[1]);

        List<RegionSummary> rows = repository.summarizeByRegion(year, mon, "全国");
        BigDecimal monthTotal = rows.stream().map(RegionSummary::totalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal regionAmt = rows.stream()
                .filter(r -> regionKey.equals(r.region()))
                .map(RegionSummary::totalAmount)
                .findFirst()
                .orElse(BigDecimal.ZERO);

        BigDecimal factor = BigDecimal.valueOf(1 + deltaPct / 100.0);
        BigDecimal regionNew = regionAmt.multiply(factor).setScale(2, RoundingMode.HALF_UP);
        BigDecimal monthNew = monthTotal.subtract(regionAmt).add(regionNew);
        BigDecimal monthDelta = monthNew.subtract(monthTotal);

        // 用近 6 月趋势外推「全年」粗算：月均 * 12，再叠加区域增量 * 剩余月数假设
        List<MonthTrend> trends = repository.recentTrend(6);
        BigDecimal avg = trends.isEmpty() ? monthTotal
                : trends.stream().map(MonthTrend::totalAmount).reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(trends.size()), 2, RoundingMode.HALF_UP);
        BigDecimal yearBase = avg.multiply(BigDecimal.valueOf(12));
        // 假设该区域涨跌持续到年底（剩余月 ≈ 12-mon+1，简化用 6）
        int remain = Math.max(1, 13 - mon);
        BigDecimal yearImpact = regionAmt.multiply(factor.subtract(BigDecimal.ONE))
                .multiply(BigDecimal.valueOf(remain));
        BigDecimal yearNew = yearBase.add(yearImpact);

        List<Map<String, Object>> series = new ArrayList<>();
        for (RegionSummary r : rows) {
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("region", r.region());
            BigDecimal base = r.totalAmount();
            BigDecimal sim = regionKey.equals(r.region()) ? regionNew : base;
            point.put("base", base);
            point.put("simulated", sim);
            series.add(point);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("region", regionKey);
        result.put("deltaPct", deltaPct);
        result.put("baseMonth", month);
        result.put("regionBase", regionAmt);
        result.put("regionSimulated", regionNew);
        result.put("monthBase", monthTotal);
        result.put("monthSimulated", monthNew);
        result.put("monthDelta", monthDelta);
        result.put("yearBaseEstimate", yearBase);
        result.put("yearSimulatedEstimate", yearNew);
        result.put("yearImpact", yearImpact);
        result.put("remainMonthsAssumed", remain);
        result.put("series", series);
        result.put("narrative", String.format(
                "若「%s」再%s %.1f%%，本月销售额约 %s → %s（Δ %s）；粗算全年影响约 %s 元（假设持续 %d 个月）。",
                regionKey,
                deltaPct >= 0 ? "涨" : "跌",
                Math.abs(deltaPct),
                money(monthTotal), money(monthNew), money(monthDelta),
                money(yearImpact), remain));
        return result;
    }

    /**
     * What-if 模拟的可读文本封装，供 Agent 工具直接返回。
     * <p>核心流程：
     * <ol>
     *   <li>委托 simulate 获取完整模拟结果 Map</li>
     *   <li>提取 narrative 与区域基准/模拟值格式化为中文摘要</li>
     * </ol>
     */
    public String simulateText(String region, double deltaPct, String baseMonth) {
        Map<String, Object> m = simulate(region, deltaPct, baseMonth);
        return "【What-if 模拟】\n" + m.get("narrative") + "\n"
                + "区域基准=" + m.get("regionBase") + " → 模拟=" + m.get("regionSimulated") + "\n"
                + "可在 /whatif 页面用滑杆交互调整。";
    }

    private static String money(Object v) {
        if (v instanceof BigDecimal bd) {
            return bd.setScale(2, RoundingMode.HALF_UP).toPlainString();
        }
        return String.valueOf(v);
    }
}
