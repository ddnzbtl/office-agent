package com.example.officeagent.tool;

import com.example.officeagent.agent.StepLogContext;
import com.example.officeagent.service.AiImageService;
import com.example.officeagent.service.ChartImageService;
import com.example.officeagent.service.OutlinePptxService;
import com.example.officeagent.service.PptFromDescriptionService;
import com.example.officeagent.service.SalesPptxService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class ArtifactTool {

    private final SalesPptxService salesPptxService;
    private final OutlinePptxService outlinePptxService;
    private final ChartImageService chartImageService;
    private final AiImageService aiImageService;
    private final PptFromDescriptionService pptFromDescriptionService;

    public ArtifactTool(SalesPptxService salesPptxService,
                        OutlinePptxService outlinePptxService,
                        ChartImageService chartImageService,
                        AiImageService aiImageService,
                        PptFromDescriptionService pptFromDescriptionService) {
        this.salesPptxService = salesPptxService;
        this.outlinePptxService = outlinePptxService;
        this.chartImageService = chartImageService;
        this.aiImageService = aiImageService;
        this.pptFromDescriptionService = pptFromDescriptionService;
    }

    /**
     * 基于真实销售数据生成 PPTX 并落盘。
     * <p>核心流程：
     * <ol>
     *   <li>解析 bilingual 布尔参数与 theme 皮肤</li>
     *   <li>经 StepLogContext 记录参数并调用 SalesPptxService.generate</li>
     *   <li>渲染封面/KPI/区域图/TOP 产品等幻灯片，返回 artifactNo 与下载链接</li>
     * </ol>
     */
    @Tool(description = "基于真实销售数据生成 PPTX 汇报（封面/KPI/区域图/TOP产品/结论），落盘并返回下载链接。"
            + "theme：CORPORATE/OCEAN/SUNSET/MINIMAL；bilingual=true 时中英对照。"
            + "适合「生成本月销售 PPT」「做销售汇报幻灯片」「换海洋风皮肤」「中英双语 PPT」。")
    public String generateSalesPptx(
            @ToolParam(description = "月份 yyyy-MM，如 2026-07") String month,
            @ToolParam(description = "区域：华东/华北/华南，空为全国") String region,
            @ToolParam(description = "补充说明，可空") String extraNotes,
            @ToolParam(description = "皮肤 CORPORATE|OCEAN|SUNSET|MINIMAL，可空") String theme,
            @ToolParam(description = "是否中英双语，true/false，可空") String bilingual) {
        boolean bi = StringUtils.hasText(bilingual) && ("true".equalsIgnoreCase(bilingual.trim())
                || "1".equals(bilingual.trim()) || "是".equals(bilingual.trim()));
        String params = "month=" + month + ", region=" + region + ", theme=" + theme + ", bilingual=" + bi;
        return StepLogContext.run("generateSalesPptx", params,
                () -> salesPptxService.generate(month, region, extraNotes, theme, bi));
    }

    /**
     * 按 slidesJson 大纲生成通用 PPTX。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 title</li>
     *   <li>委托 OutlinePptxService.generate 解析 JSON 幻灯片结构</li>
     *   <li>逐页渲染标题与要点，落盘并返回下载链接</li>
     * </ol>
     */
    @Tool(description = "按用户需求生成通用大纲 PPTX。先把用户意图整理为 slidesJson："
            + "{\"slides\":[{\"title\":\"页标题\",\"bullets\":[\"要点1\",\"要点2\"]}]}，"
            + "再调用本工具。适合培训、周报、方案介绍等非销售模板场景。"
            + "若用户只给自然语言描述、尚未整理 JSON，优先用 generatePptFromDescription。")
    public String generateOutlinePptx(
            @ToolParam(description = "PPT 总标题") String title,
            @ToolParam(description = "幻灯片大纲 JSON，含 slides 数组") String slidesJson) {
        return StepLogContext.run("generateOutlinePptx", "title=" + title,
                () -> outlinePptxService.generate(title, slidesJson));
    }

    /**
     * 根据自然语言描述一键生成通用 PPTX（内部自动扩写大纲）。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录描述长度</li>
     *   <li>委托 PptFromDescriptionService.generate 将描述扩写为 slides 结构</li>
     *   <li>调用大纲渲染链路落盘 PPTX 并返回下载链接</li>
     * </ol>
     */
    @Tool(description = "根据用户自然语言描述一键生成通用 PPTX（内部自动扩写大纲再落盘）。"
            + "适合「做一个关于…的PPT」「按这个描述生成演示文稿」「入职培训 PPT」「产品介绍幻灯片」。"
            + "销售业绩数据汇报请用 generateSalesPptx，不要用本工具编造销售数字。")
    public String generatePptFromDescription(
            @ToolParam(description = "PPT 主题与内容的自然语言描述，越具体越好") String description,
            @ToolParam(description = "可选总标题提示，可空") String titleHint) {
        return StepLogContext.run("generatePptFromDescription",
                "descLen=" + (description == null ? 0 : description.length()),
                () -> pptFromDescriptionService.generate(description, titleHint));
    }

    /**
     * 基于销售数据生成本地图表 PNG。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 month、region、chartType</li>
     *   <li>委托 ChartImageService.generate 取数并按 BAR_REGION/LINE_TREND/KPI_CARD 渲染</li>
     *   <li>落盘 PNG 并返回 artifactNo 与下载链接</li>
     * </ol>
     */
    @Tool(description = "基于销售数据生成本地图表 PNG：BAR_REGION（区域柱状）、LINE_TREND（近6月趋势）、"
            + "KPI_CARD（摘要卡）。返回下载链接，可在聊天中预览。")
    public String generateSalesChartImage(
            @ToolParam(description = "月份 yyyy-MM") String month,
            @ToolParam(description = "区域，空为全国") String region,
            @ToolParam(description = "BAR_REGION | LINE_TREND | KPI_CARD") String chartType) {
        String params = "month=" + month + ", region=" + region + ", chartType=" + chartType;
        return StepLogContext.run("generateSalesChartImage", params,
                () -> chartImageService.generate(month, region, chartType));
    }

    /**
     * 调用通义万相文生图并按描述落盘。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 prompt 长度与 size 提示</li>
     *   <li>委托 AiImageService.generate 调用万相 API 生成图片</li>
     *   <li>持久化为产物并返回 artifactNo 与下载链接</li>
     * </ol>
     */
    @Tool(description = "调用通义万相文生图，按用户中文描述生成图片并落盘，返回下载链接。"
            + "适合「画一张…」「生成一张…的图片」「做张插图/配图」「文生图」。"
            + "请把用户意图扩写成具体画面 prompt（主体、风格、光线、构图）再调用。"
            + "业务数字图表请用 generateSalesChartImage；看懂用户上传的图请用 askAboutImage。")
    public String generateAiImage(
            @ToolParam(description = "详细中文画面描述（可在用户原话基础上润色增强）") String prompt,
            @ToolParam(description = "尺寸提示，可空，如 1024x1024") String size) {
        return StepLogContext.run("generateAiImage", "promptLen=" + (prompt == null ? 0 : prompt.length()),
                () -> aiImageService.generate(prompt, size));
    }
}
