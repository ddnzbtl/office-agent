package com.example.officeagent.tool;

import com.example.officeagent.agent.StepLogContext;
import com.example.officeagent.service.ReportDocumentService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class ReportTool {

    private final ReportDocumentService reportDocumentService;

    public ReportTool(ReportDocumentService reportDocumentService) {
        this.reportDocumentService = reportDocumentService;
    }

    /**
     * 基于真实销售数据生成 Markdown 月报并落库。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 month、region 参数</li>
     *   <li>委托 ReportDocumentService.generateSalesReport 取数、渲染 Markdown 并持久化</li>
     *   <li>返回 reportNo 与正文预览，供后续 sendEmail/sendFeishuMessage 引用</li>
     * </ol>
     */
    @Tool(description = "基于真实销售数据生成 Markdown 月报并落库，返回 reportNo 与正文预览。"
            + "适合「生成汇报材料」场景；发送前应先生成本工具文档，再 sendFeishuMessage/sendEmail。")
    public String generateSalesReport(
            @ToolParam(description = "月份 yyyy-MM，如 2026-07") String month,
            @ToolParam(description = "区域：华东/华北/华南，空为全国") String region,
            @ToolParam(description = "补充说明，可空") String extraNotes) {
        String params = "month=" + month + ", region=" + region;
        return StepLogContext.run("generateSalesReport", params,
                () -> reportDocumentService.generateSalesReport(month, region, extraNotes));
    }

    /**
     * 按 reportNo 读取已生成汇报的全文。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 reportNo</li>
     *   <li>委托 ReportDocumentService.getReport 从库中加载</li>
     *   <li>返回完整 Markdown 正文或不存在提示</li>
     * </ol>
     */
    @Tool(description = "按 reportNo 读取已生成的汇报文档全文。")
    public String getGeneratedReport(
            @ToolParam(description = "报告编号，如 RPT202607240001") String reportNo) {
        return StepLogContext.run("getGeneratedReport", "reportNo=" + reportNo,
                () -> reportDocumentService.getReport(reportNo));
    }

    /**
     * 列出最近生成的汇报文档编号与标题。
     * <p>核心流程：
     * <ol>
     *   <li>limit 无效时默认 10 条</li>
     *   <li>经 StepLogContext 记录 limit 并调用 ReportDocumentService.listRecent</li>
     *   <li>返回 reportNo、标题等摘要列表</li>
     * </ol>
     */
    @Tool(description = "列出最近生成的汇报文档编号与标题。")
    public String listGeneratedReports(
            @ToolParam(description = "返回条数，默认 10") int limit) {
        int n = limit <= 0 ? 10 : limit;
        return StepLogContext.run("listGeneratedReports", "limit=" + n,
                () -> reportDocumentService.listRecent(n));
    }
}
