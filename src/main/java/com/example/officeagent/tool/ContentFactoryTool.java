package com.example.officeagent.tool;

import com.example.officeagent.agent.StepLogContext;
import com.example.officeagent.service.ContentPolishService;
import com.example.officeagent.service.PptTheme;
import com.example.officeagent.service.ReportPackService;
import com.example.officeagent.service.SalesComparePptxService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class ContentFactoryTool {

    private final ReportPackService reportPackService;
    private final SalesComparePptxService salesComparePptxService;
    private final ContentPolishService contentPolishService;

    public ContentFactoryTool(ReportPackService reportPackService,
                              SalesComparePptxService salesComparePptxService,
                              ContentPolishService contentPolishService) {
        this.reportPackService = reportPackService;
        this.salesComparePptxService = salesComparePptxService;
        this.contentPolishService = contentPolishService;
    }

    /**
     * 一键生成「汇报包」（Markdown + PPT + 图表 + 邮件草稿）。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 month、region、theme</li>
     *   <li>委托 ReportPackService.generate 串联月报、PPT、图表与邮件草稿生成</li>
     *   <li>返回各产物编号、下载链接与建议发送链路</li>
     * </ol>
     */
    @Tool(description = "一键生成「汇报包」：Markdown 汇报 + 销售 PPT + 区域图表 PNG + 邮件草稿。"
            + "适合「给我做一份本月汇报包」「一键出材料」。theme 可选 CORPORATE/OCEAN/SUNSET/MINIMAL。")
    public String generateReportPack(
            @ToolParam(description = "月份 yyyy-MM，如 2026-07") String month,
            @ToolParam(description = "区域：华东/华北/华南，空为全国") String region,
            @ToolParam(description = "PPT 皮肤：CORPORATE|OCEAN|SUNSET|MINIMAL") String theme,
            @ToolParam(description = "邮件收件人提示，如 dengpbs@163.com 或 部门总监") String mailToHint) {
        String params = "month=" + month + ", region=" + region + ", theme=" + theme;
        return StepLogContext.run("generateReportPack", params,
                () -> reportPackService.generate(month, region, theme, mailToHint));
    }

    /**
     * 生成对比版销售 PPT（本月 vs 上月，涨跌标色）。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 month、region、theme</li>
     *   <li>委托 SalesComparePptxService.generate 取两月数据并计算涨跌</li>
     *   <li>渲染对比幻灯片，落盘并返回下载链接</li>
     * </ol>
     */
    @Tool(description = "生成对比版销售 PPT：本月 vs 上月，销售额涨跌自动标绿/标红。"
            + "适合「做本月对比上月的 PPT」「目标与实际对比汇报」。")
    public String generateCompareSalesPptx(
            @ToolParam(description = "本月 yyyy-MM") String month,
            @ToolParam(description = "区域，空为全国") String region,
            @ToolParam(description = "皮肤 CORPORATE|OCEAN|SUNSET|MINIMAL") String theme) {
        String params = "month=" + month + ", region=" + region + ", theme=" + theme;
        return StepLogContext.run("generateCompareSalesPptx", params,
                () -> salesComparePptxService.generate(month, region, theme));
    }

    /**
     * 长文润色/口径转换（对上汇报、对客户、中英对照）。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 style 与原文长度</li>
     *   <li>委托 ContentPolishService.polish 按 EXEC_REPORT/CUSTOMER/BILINGUAL 风格改写</li>
     *   <li>返回润色后正文</li>
     * </ol>
     */
    @Tool(description = "长文润色/口径转换。style：EXEC_REPORT=对上汇报口径，CUSTOMER=对客户话术，BILINGUAL=中英对照。"
            + "适合把口语纪要改成正式材料。")
    public String polishContent(
            @ToolParam(description = "待润色原文") String rawText,
            @ToolParam(description = "EXEC_REPORT | CUSTOMER | BILINGUAL") String style) {
        return StepLogContext.run("polishContent", "style=" + style + ", len=" + (rawText == null ? 0 : rawText.length()),
                () -> contentPolishService.polish(rawText, style));
    }

    /**
     * 列出可用 PPT 模板皮肤及适用场景。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 包装执行</li>
     *   <li>遍历 PptTheme 枚举，拼接名称、标签与强调色</li>
     *   <li>附注如何在 generateSalesPptx 等工具中传入 theme 参数</li>
     * </ol>
     */
    @Tool(description = "列出可用 PPT 模板皮肤及适用场景，供用户选择后再生成 PPT。")
    public String listPptThemes() {
        return StepLogContext.run("listPptThemes", "-", () -> {
            StringBuilder sb = new StringBuilder("【PPT 模板市场】\n");
            for (PptTheme t : PptTheme.values()) {
                sb.append("- ").append(t.name()).append("：").append(t.getLabel())
                        .append("（强调色 ").append(t.getAccent()).append("）\n");
            }
            sb.append("调用 generateSalesPptx / generateReportPack / generateCompareSalesPptx 时传入 theme=名称即可切换皮肤。");
            return sb.toString();
        });
    }
}
