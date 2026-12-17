package com.example.officeagent.tool;

import com.example.officeagent.agent.RequestContext;
import com.example.officeagent.agent.StepLogContext;
import com.example.officeagent.service.AnomalyRadarService;
import com.example.officeagent.service.CrossSystemDataService;
import com.example.officeagent.service.MetricGlossaryService;
import com.example.officeagent.service.PersonalDashboardService;
import com.example.officeagent.service.WhatIfService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class DataIntelTool {

    private final AnomalyRadarService anomalyRadarService;
    private final WhatIfService whatIfService;
    private final PersonalDashboardService personalDashboardService;
    private final CrossSystemDataService crossSystemDataService;
    private final MetricGlossaryService metricGlossaryService;

    public DataIntelTool(AnomalyRadarService anomalyRadarService,
                         WhatIfService whatIfService,
                         PersonalDashboardService personalDashboardService,
                         CrossSystemDataService crossSystemDataService,
                         MetricGlossaryService metricGlossaryService) {
        this.anomalyRadarService = anomalyRadarService;
        this.whatIfService = whatIfService;
        this.personalDashboardService = personalDashboardService;
        this.crossSystemDataService = crossSystemDataService;
        this.metricGlossaryService = metricGlossaryService;
    }

    /**
     * 异常雷达：扫描掉量区域、超期回款、TOP 客户流失等异常。
     * <p>核心流程：
     * <ol>
     *   <li>解析 pushNotify 布尔值，从 RequestContext 取当前用户工号</li>
     *   <li>经 StepLogContext 记录 month 与 push 标志</li>
     *   <li>委托 AnomalyRadarService.scan 执行规则扫描，可选推送通知中心</li>
     * </ol>
     */
    @Tool(description = "异常雷达：扫描掉量区域、超期回款、TOP 客户流失，并可推送到通知中心。"
            + "适合「有没有异常」「主动预警」场景。")
    public String runAnomalyRadar(
            @ToolParam(description = "月份 yyyy-MM") String month,
            @ToolParam(description = "是否推送通知 true/false") String pushNotify) {
        boolean push = pushNotify != null && ("true".equalsIgnoreCase(pushNotify) || "1".equals(pushNotify));
        String emp = RequestContext.userEmpNo();
        return StepLogContext.run("runAnomalyRadar", "month=" + month + ", push=" + push,
                () -> anomalyRadarService.scan(month, push, emp));
    }

    /**
     * What-if 模拟：区域销售额涨跌对全年的影响。
     * <p>核心流程：
     * <ol>
     *   <li>deltaPct 为空默认 +10%，经 StepLogContext 记录 region 与 delta</li>
     *   <li>委托 WhatIfService.simulateText 基于 baseMonth 基准数据推演</li>
     *   <li>返回模拟结论中文文本</li>
     * </ol>
     */
    @Tool(description = "What-if 模拟：如「华东再涨 10% 全年怎样」。deltaPct 为百分比数字。")
    public String whatIfSimulate(
            @ToolParam(description = "区域 华东/华北/华南") String region,
            @ToolParam(description = "涨跌百分比，如 10 或 -5") Double deltaPct,
            @ToolParam(description = "基准月 yyyy-MM") String baseMonth) {
        double d = deltaPct == null ? 10 : deltaPct;
        return StepLogContext.run("whatIfSimulate", "region=" + region + ", delta=" + d,
                () -> whatIfService.simulateText(region, d, baseMonth));
    }

    /**
     * 自然语言取数看板：一句话生成临时图表数据。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 nlQuery 与 month</li>
     *   <li>委托 PersonalDashboardService.generateBoardText 解析意图并取数</li>
     *   <li>返回看板 ID、图表类型与数据点摘要</li>
     * </ol>
     */
    @Tool(description = "自然语言取数看板：一句话生成临时图表数据（区域/趋势/客户/产品）。")
    public String generateTempBoard(
            @ToolParam(description = "自然语言，如 看本月各区域销售额") String nlQuery,
            @ToolParam(description = "月份 yyyy-MM") String month) {
        return StepLogContext.run("generateTempBoard", "q=" + nlQuery,
                () -> personalDashboardService.generateBoardText(nlQuery, month));
    }

    /**
     * 收藏临时看板到个人 Dashboard。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 boardId</li>
     *   <li>委托 PersonalDashboardService.favorite 持久化 title、chartType 与 pointsJson</li>
     *   <li>返回收藏结果确认</li>
     * </ol>
     */
    @Tool(description = "收藏临时看板到个人 Dashboard。")
    public String favoriteDashboard(
            @ToolParam(description = "看板 ID") String boardId,
            @ToolParam(description = "标题") String title,
            @ToolParam(description = "图表类型") String chartType,
            @ToolParam(description = "点数 JSON，可空") String pointsJson) {
        return StepLogContext.run("favoriteDashboard", "id=" + boardId,
                () -> personalDashboardService.favorite(boardId, title, chartType, pointsJson));
    }

    /**
     * 跨系统假数据源查询（ERP/CRM/ATTENDANCE 演示集成）。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 system 与 queryHint</li>
     *   <li>委托 CrossSystemDataService.query 路由至对应 Mock 数据源</li>
     *   <li>返回格式化查询结果文本</li>
     * </ol>
     */
    @Tool(description = "跨系统假数据源：ERP 应收 / CRM 商机 / ATTENDANCE 考勤。用于企业集成演示。")
    public String queryCrossSystem(
            @ToolParam(description = "ERP | CRM | ATTENDANCE") String system,
            @ToolParam(description = "查询意图，可空") String queryHint) {
        return StepLogContext.run("queryCrossSystem", "system=" + system,
                () -> crossSystemDataService.query(system, queryHint));
    }

    /**
     * 指标释义库：先讲口径再出数。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 metricName</li>
     *   <li>委托 MetricGlossaryService.explain 匹配指标定义与计算公式</li>
     *   <li>返回口径说明文本，禁止 Agent 自行编造定义</li>
     * </ol>
     */
    @Tool(description = "指标释义库：先讲口径再出数。问「毛利率怎么算」必须先调本工具，禁止编造。")
    public String explainMetric(
            @ToolParam(description = "指标名，如 毛利率/销售额/环比") String metricName) {
        return StepLogContext.run("explainMetric", "metric=" + metricName,
                () -> metricGlossaryService.explain(metricName));
    }
}
