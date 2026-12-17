package com.example.officeagent.service;

import com.example.officeagent.domain.Models.ArtifactView;
import com.example.officeagent.domain.Models.RegionSummary;
import com.example.officeagent.repository.OfficeRepository;
import org.apache.poi.sl.usermodel.ShapeType;
import org.apache.poi.sl.usermodel.TextParagraph;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFAutoShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.apache.poi.xslf.usermodel.XSLFTextParagraph;
import org.apache.poi.xslf.usermodel.XSLFTextRun;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 对比版 PPT：本月 vs 上月，自动标红/标绿。
 */
@Service
public class SalesComparePptxService {

    private final OfficeRepository repository;
    private final ArtifactStorageService storage;

    public SalesComparePptxService(OfficeRepository repository, ArtifactStorageService storage) {
        this.repository = repository;
        this.storage = storage;
    }

    /**
     * 生成本月 vs 上月销售对比 PPT，涨跌自动标红/标绿。
     * <p>核心流程：
     * <ol>
     *   <li>校验 month 格式，计算 previousMonth</li>
     *   <li>分别查询本月与上月区域汇总，计算整体与分区域差额</li>
     *   <li>创建封面、整体对比、分区域对比、解读建议四页并落盘</li>
     * </ol>
     */
    public String generate(String month, String region, String themeRaw) {
        if (!StringUtils.hasText(month) || !month.matches("\\d{4}-\\d{2}")) {
            return "月份格式错误，请使用 yyyy-MM。";
        }
        String prev = previousMonth(month);
        String regionKey = StringUtils.hasText(region) ? region.trim() : "全国";
        PptTheme theme = PptTheme.from(themeRaw);

        String[] curParts = month.split("-");
        String[] prevParts = prev.split("-");
        List<RegionSummary> cur = repository.summarizeByRegion(
                Integer.parseInt(curParts[0]), Integer.parseInt(curParts[1]), regionKey);
        List<RegionSummary> last = repository.summarizeByRegion(
                Integer.parseInt(prevParts[0]), Integer.parseInt(prevParts[1]), regionKey);

        BigDecimal curTotal = sum(cur);
        BigDecimal lastTotal = sum(last);
        long curOrders = cur.stream().mapToLong(RegionSummary::orderCount).sum();
        long lastOrders = last.stream().mapToLong(RegionSummary::orderCount).sum();
        BigDecimal delta = curTotal.subtract(lastTotal);
        boolean up = delta.signum() >= 0;

        String title = month + " vs " + prev + " " + regionKey + " 对比汇报";

        try (XMLSlideShow ppt = new XMLSlideShow()) {
            ppt.setPageSize(new Dimension(1280, 720));
            Color accent = Color.decode(theme.getAccent());
            Color green = new Color(5, 150, 105);
            Color red = new Color(220, 38, 38);

            XSLFSlide cover = ppt.createSlide();
            bar(cover, accent);
            title(cover, title, 50, 250, 36, accent);
            body(cover, "模板：" + theme.getLabel() + "\n涨跌自动着色：增长=绿，下降=红", 50, 360, 18, new Color(51, 65, 85));

            XSLFSlide kpi = ppt.createSlide();
            bar(kpi, accent);
            title(kpi, "一、整体对比", 40, 40, 30, accent);
            String kpiText = "本月销售额：" + money(curTotal) + " 元（" + curOrders + " 单）\n"
                    + "上月销售额：" + money(lastTotal) + " 元（" + lastOrders + " 单）\n"
                    + "差额：" + (up ? "+" : "") + money(delta) + " 元（" + pct(lastTotal, curTotal) + "）";
            body(kpi, kpiText, 40, 120, 22, up ? green : red);

            XSLFSlide regionSlide = ppt.createSlide();
            bar(regionSlide, accent);
            title(regionSlide, "二、分区域对比", 40, 40, 30, accent);
            Map<String, BigDecimal> lastMap = new HashMap<>();
            for (RegionSummary r : last) {
                lastMap.put(r.region(), r.totalAmount());
            }
            StringBuilder sb = new StringBuilder();
            for (RegionSummary r : cur) {
                BigDecimal prevAmt = lastMap.getOrDefault(r.region(), BigDecimal.ZERO);
                BigDecimal d = r.totalAmount().subtract(prevAmt);
                boolean rise = d.signum() >= 0;
                sb.append(r.region()).append("：本月 ").append(money(r.totalAmount()))
                        .append(" / 上月 ").append(money(prevAmt))
                        .append(" → ").append(rise ? "↑ +" : "↓ ")
                        .append(money(d)).append("（").append(pct(prevAmt, r.totalAmount())).append("）\n");
            }
            body(regionSlide, sb.toString(), 40, 110, 18, new Color(51, 65, 85));

            XSLFSlide end = ppt.createSlide();
            bar(end, accent);
            title(end, "三、解读建议", 40, 40, 30, accent);
            String advice = up
                    ? "整体环比上升，建议复盘增长区域打法并复制到弱势区域。"
                    : "整体环比下降，建议排查掉量区域与产品结构，下周给出补救动作。";
            body(end, advice, 40, 120, 22, new Color(51, 65, 85));

            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ppt.write(bos);
            ArtifactView view = storage.save(
                    ArtifactStorageService.KIND_PPTX_SALES,
                    title,
                    title.replaceAll("[\\\\/:*?\"<>|\\s]", "_") + ".pptx",
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                    bos.toByteArray(),
                    null,
                    "{\"type\":\"COMPARE\",\"month\":\"" + month + "\",\"prev\":\"" + prev + "\"}");
            return storage.toolResultText(view);
        } catch (Exception e) {
            return "对比 PPT 生成失败：" + e.getMessage();
        }
    }

    private static String previousMonth(String month) {
        String[] p = month.split("-");
        int y = Integer.parseInt(p[0]);
        int m = Integer.parseInt(p[1]) - 1;
        if (m <= 0) {
            m = 12;
            y--;
        }
        return String.format("%04d-%02d", y, m);
    }

    private static BigDecimal sum(List<RegionSummary> rows) {
        return rows.stream().map(RegionSummary::totalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String money(BigDecimal v) {
        return v == null ? "0.00" : v.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String pct(BigDecimal base, BigDecimal cur) {
        if (base == null || base.compareTo(BigDecimal.ZERO) == 0) {
            return "N/A";
        }
        BigDecimal p = cur.subtract(base).multiply(new BigDecimal("100"))
                .divide(base, 1, RoundingMode.HALF_UP);
        return (p.signum() >= 0 ? "+" : "") + p.toPlainString() + "%";
    }

    private void bar(XSLFSlide slide, Color accent) {
        XSLFAutoShape shape = slide.createAutoShape();
        shape.setShapeType(ShapeType.RECT);
        shape.setAnchor(new Rectangle(0, 0, 18, 720));
        shape.setFillColor(accent);
    }

    private void title(XSLFSlide slide, String text, int x, int y, double size, Color color) {
        XSLFTextBox box = slide.createTextBox();
        box.setAnchor(new Rectangle(x, y, 1100, 60));
        XSLFTextParagraph p = box.addNewTextParagraph();
        p.setTextAlign(TextParagraph.TextAlign.LEFT);
        XSLFTextRun run = p.addNewTextRun();
        run.setText(text);
        run.setBold(true);
        run.setFontSize(size);
        run.setFontFamily("微软雅黑");
        run.setFontColor(color);
    }

    private void body(XSLFSlide slide, String text, int x, int y, double size, Color color) {
        XSLFTextBox box = slide.createTextBox();
        box.setAnchor(new Rectangle(x, y, 1100, 500));
        for (String line : text.split("\n")) {
            XSLFTextParagraph p = box.addNewTextParagraph();
            XSLFTextRun run = p.addNewTextRun();
            run.setText(line);
            run.setFontSize(size);
            run.setFontFamily("微软雅黑");
            run.setFontColor(color);
        }
    }
}
