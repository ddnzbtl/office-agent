package com.example.officeagent.service;

import com.example.officeagent.agent.RoundSideEffects;
import com.example.officeagent.domain.InlineCard;
import com.example.officeagent.domain.Models.ProductRank;
import com.example.officeagent.domain.Models.RegionSummary;
import com.example.officeagent.repository.OfficeRepository;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 一键汇报包：MD 汇报 + PPT + 图表 + 邮件草稿。
 */
@Service
public class ReportPackService {

    private static final Pattern ART_NO = Pattern.compile("编号：(ART\\d+)");

    private final ReportDocumentService reportDocumentService;
    private final SalesPptxService salesPptxService;
    private final ChartImageService chartImageService;
    private final OfficeRepository repository;

    public ReportPackService(ReportDocumentService reportDocumentService,
                             SalesPptxService salesPptxService,
                             ChartImageService chartImageService,
                             OfficeRepository repository) {
        this.reportDocumentService = reportDocumentService;
        this.salesPptxService = salesPptxService;
        this.chartImageService = chartImageService;
        this.repository = repository;
    }

    /**
     * 一键生成完整汇报包：Markdown 汇报 + PPT + 图表 + 邮件草稿。
     * <p>核心流程：
     * <ol>
     *   <li>依次调用 generateSalesReport、SalesPptx、ChartImage 生成三类材料</li>
     *   <li>从返回文本中提取 reportNo 与 artifactNo</li>
     *   <li>组装 KPI 卡片、邮件草稿及 sendEmail 调用指引</li>
     * </ol>
     */
    public String generate(String month, String region, String theme, String mailToHint) {
        String regionKey = StringUtils.hasText(region) ? region.trim() : "全国";
        String reportResult = reportDocumentService.generateSalesReport(month, regionKey, "汇报包自动生成");
        if (reportResult.contains("月份格式错误") || reportResult.startsWith("指定条件下无销售数据")
                || reportResult.contains("区域参数无效")) {
            return reportResult;
        }
        String pptResult = salesPptxService.generate(month, regionKey, "汇报包", theme, false);
        String chartResult = chartImageService.generate(month, regionKey, "BAR_REGION");

        String reportNo = extractBetween(reportResult, "报告编号：", "\n");
        if (!StringUtils.hasText(reportNo)) {
            reportNo = extractBetween(reportResult, "编号：", "\n");
        }
        String pptNo = extractArtNo(pptResult);
        String chartNo = extractArtNo(chartResult);

        String[] parts = month.trim().split("-");
        int year = Integer.parseInt(parts[0]);
        int mon = Integer.parseInt(parts[1]);
        List<RegionSummary> rows = repository.summarizeByRegion(year, mon, regionKey);
        BigDecimal total = rows.stream().map(RegionSummary::totalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        long orders = rows.stream().mapToLong(RegionSummary::orderCount).sum();
        List<ProductRank> tops = repository.topProducts(year, mon, regionKey, 1);

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("month", month);
        metrics.put("region", regionKey);
        metrics.put("salesAmount", total);
        metrics.put("orderCount", orders);
        metrics.put("topProduct", tops.isEmpty() ? "-" : tops.get(0).productName());
        metrics.put("reportNo", reportNo);
        metrics.put("pptArtifactNo", pptNo);
        metrics.put("chartArtifactNo", chartNo);
        RoundSideEffects.addCard(InlineCard.kpi(month + " " + regionKey + " 汇报包 KPI", metrics));

        String to = StringUtils.hasText(mailToHint) ? mailToHint.trim() : "部门总监";
        String subject = month + " " + regionKey + " 销售汇报包";
        String body = "您好，\n\n附件为 " + month + " " + regionKey
                + " 销售汇报材料（PPT + 图表）。\n关键结论请见正文汇报文档。\n\n——智能办公 Agent";

        StringBuilder sb = new StringBuilder();
        sb.append("【汇报包已生成】\n");
        sb.append("- Markdown 汇报：").append(reportNo == null ? "(见上)" : reportNo).append("\n");
        sb.append("- PPT：").append(pptNo == null ? pptResult : pptNo).append("\n");
        sb.append("- 图表：").append(chartNo == null ? chartResult : chartNo).append("\n\n");
        sb.append("【邮件草稿】\n");
        sb.append("收件人建议：").append(to).append("\n");
        sb.append("主题：").append(subject).append("\n");
        sb.append("正文：\n").append(body).append("\n\n");
        sb.append("请调用 sendEmail(to=").append(to)
                .append(", subject=").append(subject)
                .append(", artifactNos=");
        if (StringUtils.hasText(pptNo) || StringUtils.hasText(chartNo)) {
            sb.append(StringUtils.hasText(pptNo) ? pptNo : "");
            if (StringUtils.hasText(pptNo) && StringUtils.hasText(chartNo)) sb.append(",");
            sb.append(StringUtils.hasText(chartNo) ? chartNo : "");
        }
        if (StringUtils.hasText(reportNo)) {
            sb.append(", reportNo=").append(reportNo);
        }
        sb.append(", confirm=true) 完成发送。\n");
        sb.append(pptResult).append("\n").append(chartResult);
        return sb.toString();
    }

    private static String extractArtNo(String text) {
        if (text == null) return null;
        Matcher m = ART_NO.matcher(text);
        return m.find() ? m.group(1) : null;
    }

    private static String extractBetween(String text, String start, String end) {
        if (text == null) return null;
        int i = text.indexOf(start);
        if (i < 0) return null;
        int from = i + start.length();
        int j = text.indexOf(end, from);
        if (j < 0) j = Math.min(text.length(), from + 40);
        return text.substring(from, j).trim();
    }
}
