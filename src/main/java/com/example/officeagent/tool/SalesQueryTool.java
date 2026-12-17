package com.example.officeagent.tool;

import com.example.officeagent.agent.StepLogContext;
import com.example.officeagent.service.SalesAnalyticsService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class SalesQueryTool {

    private final SalesAnalyticsService salesAnalyticsService;

    public SalesQueryTool(SalesAnalyticsService salesAnalyticsService) {
        this.salesAnalyticsService = salesAnalyticsService;
    }

    /**
     * 按月份/区域查询销售汇总（只读取数）。
     * <p>核心流程：
     * <ol>
     *   <li>拼接 month、region 参数字符串</li>
     *   <li>经 StepLogContext 记录步骤并调用 SalesAnalyticsService.summarize</li>
     *   <li>返回各区域销售额、订单数、环比等中文汇总文本</li>
     * </ol>
     */
    @Tool(description = "查询销售汇总数据。支持按月份、区域过滤，返回各区域销售额、订单数、环比、TOP 产品。"
            + "适用于「本月销售额」「华东区业绩」等业务取数。禁止删改数据。")
    public String querySalesData(
            @ToolParam(description = "月份，格式 yyyy-MM，如 2026-07；本月请传 2026-07") String month,
            @ToolParam(description = "区域：华东/华北/华南，留空表示全国") String region) {
        String params = "month=" + month + ", region=" + (region == null || region.isBlank() ? "全国" : region);
        return StepLogContext.run("querySalesData", params,
                () -> salesAnalyticsService.summarize(month, region));
    }

    /**
     * 查询近 N 个月销售趋势（金额与订单量）。
     * <p>核心流程：
     * <ol>
     *   <li>months 为空时默认回溯 6 个月</li>
     *   <li>经 StepLogContext 记录步骤并调用 SalesAnalyticsService.trend</li>
     *   <li>返回按月序列的趋势分析文本</li>
     * </ol>
     */
    @Tool(description = "查询近若干个月的销售趋势（金额与订单量），用于汇报中的趋势分析。")
    public String querySalesTrend(
            @ToolParam(description = "回溯月数，建议 3~12，默认 6") Integer months) {
        int m = months == null ? 6 : months;
        return StepLogContext.run("querySalesTrend", "months=" + m,
                () -> salesAnalyticsService.trend(m));
    }

    /**
     * 查询指定月份产品销售额 TOP N 排行。
     * <p>核心流程：
     * <ol>
     *   <li>limit 为空默认 5，上限截断为 20</li>
     *   <li>经 StepLogContext 记录步骤并调用 SalesAnalyticsService.topProducts</li>
     *   <li>返回产品排行中文列表</li>
     * </ol>
     */
    @Tool(description = "查询指定月份的产品销售额排行 TOP N。")
    public String queryTopProducts(
            @ToolParam(description = "月份 yyyy-MM") String month,
            @ToolParam(description = "区域，可空表示全国") String region,
            @ToolParam(description = "返回条数，默认 5") Integer limit) {
        int n = limit == null ? 5 : Math.min(limit, 20);
        String params = "month=" + month + ", region=" + region + ", limit=" + n;
        return StepLogContext.run("queryTopProducts", params,
                () -> salesAnalyticsService.topProducts(month, region, n));
    }
}
