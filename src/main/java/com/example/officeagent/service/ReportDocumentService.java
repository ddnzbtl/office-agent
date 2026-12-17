package com.example.officeagent.service;

import com.example.officeagent.agent.RequestContext;
import com.example.officeagent.domain.Models.ProductRank;
import com.example.officeagent.domain.Models.RegionSummary;
import com.example.officeagent.domain.Models.ReportView;
import com.example.officeagent.repository.OfficeRepository;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 将销售取数结果固化为可审计的 Markdown 汇报文档（企业「材料落库」能力）。
 */
@Service
public class ReportDocumentService {

    private final OfficeRepository repository;
    private final SalesAnalyticsService salesAnalyticsService;

    public ReportDocumentService(OfficeRepository repository, SalesAnalyticsService salesAnalyticsService) {
        this.repository = repository;
        this.salesAnalyticsService = salesAnalyticsService;
    }

    /**
     * 基于真实销售数据生成 Markdown 销售月报并落库，供审计与邮件引用。
     * <p>核心流程：
     * <ol>
     *   <li>调用 summarize 校验参数与数据有效性</li>
     *   <li>查询区域明细、TOP 产品，组装四段式 Markdown 正文</li>
     *   <li>生成 reportNo，insertReport 落库并返回预览与编号</li>
     * </ol>
     */
    public String generateSalesReport(String month, String region, String extraNotes) {
        String summary = salesAnalyticsService.summarize(month, region);
        if (summary.contains("月份格式错误") || summary.contains("区域参数无效") || summary.startsWith("指定条件下无销售数据")) {
            return summary;
        }

        String regionKey = (region == null || region.isBlank()) ? "全国" : region.trim();
        String[] parts = month.trim().split("-");
        int year = Integer.parseInt(parts[0]);
        int mon = Integer.parseInt(parts[1]);

        List<RegionSummary> rows = repository.summarizeByRegion(year, mon, regionKey);
        BigDecimal total = rows.stream().map(RegionSummary::totalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        long orders = rows.stream().mapToLong(RegionSummary::orderCount).sum();
        List<ProductRank> tops = repository.topProducts(year, mon, regionKey, 5);

        String reportNo = "RPT" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + ThreadLocalRandom.current().nextInt(10, 99);
        String title = month + " " + regionKey + " 销售月报";

        StringBuilder md = new StringBuilder();
        md.append("# ").append(title).append("\n\n");
        md.append("> 报告编号：").append(reportNo).append("  \n");
        md.append("> 生成时间：").append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
                .append("  \n");
        md.append("> 生成人：").append(RequestContext.userEmpNo()).append("\n\n");
        md.append("## 一、核心指标\n\n");
        md.append("| 指标 | 数值 |\n|------|------|\n");
        md.append("| 销售额 | ").append(money(total)).append(" 元 |\n");
        md.append("| 订单数 | ").append(orders).append(" |\n");
        md.append("| 覆盖区域 | ").append(rows.size()).append(" |\n\n");

        md.append("## 二、区域明细\n\n");
        for (RegionSummary r : rows) {
            md.append("- **").append(r.region()).append("**：")
                    .append(money(r.totalAmount())).append(" 元 / ")
                    .append(r.orderCount()).append(" 单\n");
        }
        md.append("\n## 三、TOP 产品\n\n");
        int i = 1;
        for (ProductRank p : tops) {
            md.append(i++).append(". ").append(p.productName())
                    .append("（").append(p.category()).append("）— ")
                    .append(money(p.totalAmount())).append(" 元\n");
        }

        md.append("\n## 四、结论与建议\n\n");
        if (!rows.isEmpty()) {
            RegionSummary top = rows.get(0);
            md.append("1. 本月表现最好区域为 **").append(top.region())
                    .append("**，贡献销售额 ").append(money(top.totalAmount())).append(" 元。\n");
        }
        md.append("2. 建议下周例会重点复盘 TOP 产品动销与低表现区域对策。\n");
        if (StringUtils.hasText(extraNotes)) {
            md.append("3. 补充说明：").append(extraNotes.trim()).append("\n");
        }
        md.append("\n---\n*本报告由 Office Agent 基于真实销售库自动生成，数字可追溯。*\n");

        long id = repository.insertReport(
                reportNo, title, "SALES", month, regionKey, md.toString(),
                RequestContext.userEmpNo(),
                RequestContext.sessionId(),
                RequestContext.requestId()
        );

        return "已生成销售汇报并落库：reportNo=" + reportNo + "，id=" + id + "。\n\n"
                + "【报告预览】\n" + md
                + "\n（可将 reportNo 发给同事，或继续 sendFeishuMessage / sendEmail 推送正文。）";
    }

    /**
     * 按 reportNo 查询已落库的销售汇报 Markdown 全文。
     * <p>核心流程：
     * <ol>
     *   <li>校验 reportNo 非空</li>
     *   <li>repository.findReportByNo 查询</li>
     *   <li>拼接标题与 contentMd 返回</li>
     * </ol>
     */
    public String getReport(String reportNo) {
        if (!StringUtils.hasText(reportNo)) {
            return "请提供 reportNo。";
        }
        Optional<ReportView> opt = repository.findReportByNo(reportNo.trim());
        if (opt.isEmpty()) {
            return "未找到报告 " + reportNo + "。";
        }
        ReportView r = opt.get();
        return "报告 " + r.reportNo() + " / " + r.title() + "\n\n" + r.contentMd();
    }

    /**
     * 列出最近生成的汇报文档摘要列表。
     * <p>核心流程：
     * <ol>
     *   <li>将 limit 限制在 1~20 范围</li>
     *   <li>repository.listReports 获取 ReportView 列表</li>
     *   <li>格式化 reportNo、title、createdAt 为文本</li>
     * </ol>
     */
    public String listRecent(int limit) {
        List<ReportView> list = repository.listReports(Math.min(Math.max(limit, 1), 20));
        if (list.isEmpty()) {
            return "暂无已生成的汇报文档。";
        }
        StringBuilder sb = new StringBuilder("【最近汇报】\n");
        for (ReportView r : list) {
            sb.append("- ").append(r.reportNo()).append(" | ").append(r.title())
                    .append(" | ").append(r.createdAt()).append("\n");
        }
        return sb.toString().trim();
    }

    private String money(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
