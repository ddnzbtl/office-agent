package com.example.officeagent.service;

import com.example.officeagent.agent.RoundSideEffects;
import com.example.officeagent.domain.InlineCard;
import com.example.officeagent.domain.Models.MonthTrend;
import com.example.officeagent.domain.Models.ProductRank;
import com.example.officeagent.domain.Models.RegionSummary;
import com.example.officeagent.repository.OfficeRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 销售数据分析服务：汇总、趋势、产品排行等取数与 KPI 卡片输出。
 */
@Service
public class SalesAnalyticsService {

    private final OfficeRepository repository;
    private final DataScopeService dataScopeService;

    public SalesAnalyticsService(OfficeRepository repository, DataScopeService dataScopeService) {
        this.repository = repository;
        this.dataScopeService = dataScopeService;
    }

    /**
     * 按月份与区域汇总销售数据，含环比与 TOP 产品，并推送 KPI 卡片。
     * <p>核心流程：
     * <ol>
     *   <li>解析并校验 month、region 参数格式</li>
     *   <li>经 DataScopeService 收窄有效区域，追加权限沙箱说明</li>
     *   <li>查询区域汇总、环比上月、TOP5 产品，组装文本并 addCard</li>
     * </ol>
     */
    public String summarize(String month, String region) {
        ParsedPeriod period = parseMonth(month);
        if (period == null) {
            return "月份格式错误，请使用 yyyy-MM，例如 2026-07。";
        }
        String regionKey = normalizeRegion(region);
        if (regionKey == null) {
            return "区域参数无效，仅支持：华东、华北、华南，或留空查全国。";
        }

        String effective = dataScopeService.resolveEffectiveRegion(regionKey);
        String scopeNote = "";
        if (!effective.equals(regionKey) && "全国".equals(regionKey)) {
            scopeNote = "\n（权限沙箱：请求全国 → 收窄为「" + effective + "」。" + dataScopeService.scopeHint() + "）";
            regionKey = effective;
        } else if (!"全国".equals(effective) && "全国".equals(regionKey)) {
            regionKey = effective;
            scopeNote = "\n（" + dataScopeService.scopeHint() + "）";
        } else if (!"全国".equals(effective) && !effective.equals(regionKey)) {
            scopeNote = "\n（权限沙箱：无权查看「" + regionKey + "」，已收窄为「" + effective + "」。）";
            regionKey = effective;
        }

        List<RegionSummary> rows = repository.summarizeByRegion(period.year(), period.month(), regionKey);
        if (rows.isEmpty()) {
            return "指定条件下无销售数据：" + month + " / " + regionKey;
        }

        BigDecimal total = BigDecimal.ZERO;
        long count = 0;
        StringBuilder sb = new StringBuilder();
        sb.append("【销售汇总】").append(month);
        if (!"全国".equals(regionKey)) {
            sb.append(" / ").append(regionKey);
        }
        sb.append("\n");
        if (!scopeNote.isEmpty()) {
            sb.append(scopeNote.trim()).append("\n");
        }
        for (RegionSummary row : rows) {
            total = total.add(row.totalAmount());
            count += row.orderCount();
            sb.append("- ").append(row.region())
                    .append("：金额=").append(money(row.totalAmount()))
                    .append(" 元，订单数=").append(row.orderCount()).append("\n");
        }
        sb.append("合计：金额=").append(money(total)).append(" 元，订单数=").append(count).append("\n");

        BigDecimal prev = repository.sumAmount(period.year(), period.month() - 1, regionKey);
        if (period.month() > 1 && prev.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal diff = total.subtract(prev);
            BigDecimal rate = diff.multiply(BigDecimal.valueOf(100))
                    .divide(prev, 1, RoundingMode.HALF_UP);
            sb.append("环比上月：").append(diff.signum() >= 0 ? "+" : "")
                    .append(money(diff)).append(" 元（")
                    .append(rate.signum() >= 0 ? "+" : "").append(rate).append("%）\n");
        }

        List<ProductRank> tops = repository.topProducts(period.year(), period.month(), regionKey, 5);
        if (!tops.isEmpty()) {
            sb.append("TOP 产品：\n");
            int i = 1;
            for (ProductRank p : tops) {
                sb.append("  ").append(i++).append(". ").append(p.productName())
                        .append("（").append(p.category()).append("）")
                        .append(" 金额=").append(money(p.totalAmount()))
                        .append(" / 单量=").append(p.orderCount()).append("\n");
            }
        }

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("month", month);
        metrics.put("region", regionKey);
        metrics.put("salesAmount", total);
        metrics.put("orderCount", count);
        metrics.put("topProduct", tops.isEmpty() ? "-" : tops.get(0).productName());
        RoundSideEffects.addCard(InlineCard.kpi(month + " " + regionKey + " 销售 KPI", metrics));

        return sb.toString().trim();
    }

    /**
     * 查询近 N 个月销售趋势并格式化为可读文本。
     * <p>核心流程：
     * <ol>
     *   <li>将 months 限制在 3~12 范围内</li>
     *   <li>从 repository 获取 MonthTrend 列表</li>
     *   <li>倒序输出每月金额与订单数</li>
     * </ol>
     */
    public String trend(int months) {
        List<MonthTrend> trends = repository.recentTrend(Math.min(Math.max(months, 3), 12));
        if (trends.isEmpty()) {
            return "暂无趋势数据。";
        }
        StringBuilder sb = new StringBuilder("【近 ").append(trends.size()).append(" 个月销售趋势】\n");
        for (int i = trends.size() - 1; i >= 0; i--) {
            MonthTrend t = trends.get(i);
            sb.append("- ").append(t.month()).append("：金额=")
                    .append(money(t.totalAmount())).append("，订单=")
                    .append(t.orderCount()).append("\n");
        }
        return sb.toString().trim();
    }

    /**
     * 查询指定月份与区域的产品销量排行。
     * <p>核心流程：
     * <ol>
     *   <li>解析并校验 month、region 参数</li>
     *   <li>调用 repository.topProducts 取前 limit 名</li>
     *   <li>格式化产品名、金额、单量为排行文本</li>
     * </ol>
     */
    public String topProducts(String month, String region, int limit) {
        ParsedPeriod period = parseMonth(month);
        if (period == null) {
            return "月份格式错误，请使用 yyyy-MM。";
        }
        String regionKey = normalizeRegion(region);
        if (regionKey == null) {
            return "区域参数无效。";
        }
        List<ProductRank> tops = repository.topProducts(period.year(), period.month(), regionKey, limit);
        if (tops.isEmpty()) {
            return "无产品排行数据。";
        }
        StringBuilder sb = new StringBuilder("【产品排行】").append(month).append(" / ").append(regionKey).append("\n");
        int i = 1;
        for (ProductRank p : tops) {
            sb.append(i++).append(". ").append(p.productName())
                    .append(" | ").append(money(p.totalAmount())).append(" 元 | ")
                    .append(p.orderCount()).append(" 单\n");
        }
        return sb.toString().trim();
    }

    private ParsedPeriod parseMonth(String month) {
        if (month == null || !month.matches("\\d{4}-\\d{2}")) {
            return null;
        }
        String[] parts = month.split("-");
        return new ParsedPeriod(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
    }

    private String normalizeRegion(String region) {
        if (region == null || region.isBlank() || "全国".equals(region.trim())) {
            return "全国";
        }
        String trimmed = region.trim();
        return switch (trimmed) {
            case "华东", "华北", "华南" -> trimmed;
            default -> null;
        };
    }

    private String money(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private record ParsedPeriod(int year, int month) {
    }
}
