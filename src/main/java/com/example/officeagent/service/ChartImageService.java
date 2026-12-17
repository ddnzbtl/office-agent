package com.example.officeagent.service;

import com.example.officeagent.domain.Models.MonthTrend;
import com.example.officeagent.domain.Models.ProductRank;
import com.example.officeagent.domain.Models.RegionSummary;
import com.example.officeagent.domain.Models.ArtifactView;
import com.example.officeagent.repository.OfficeRepository;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 本地图表渲染服务：生成销售柱状图、趋势折线图、KPI 卡片 PNG。
 */
@Service
public class ChartImageService {

    public enum ChartType {
        BAR_REGION, LINE_TREND, KPI_CARD
    }

    private final OfficeRepository repository;
    private final ArtifactStorageService storage;

    public ChartImageService(OfficeRepository repository, ArtifactStorageService storage) {
        this.repository = repository;
        this.storage = storage;
    }

    /**
     * 按图表类型生成销售相关 PNG 图表并落盘为附件。
     * <p>核心流程：
     * <ol>
     *   <li>解析 chartType（BAR_REGION / LINE_TREND / KPI_CARD）</li>
     *   <li>从 repository 取数，调用对应 render 方法生成 PNG 字节</li>
     *   <li>以 PNG_CHART 类型落盘并返回 toolResultText</li>
     * </ol>
     */
    public String generate(String month, String region, String chartTypeRaw) {
        ChartType type = parseType(chartTypeRaw);
        if (!StringUtils.hasText(month) || !month.matches("\\d{4}-\\d{2}")) {
            return "月份格式错误，请使用 yyyy-MM，例如 2026-07。";
        }
        String[] parts = month.trim().split("-");
        int year = Integer.parseInt(parts[0]);
        int mon = Integer.parseInt(parts[1]);
        String regionKey = StringUtils.hasText(region) ? region.trim() : "全国";

        try {
            byte[] png;
            String title;
            switch (type) {
                case LINE_TREND -> {
                    List<MonthTrend> trend = new ArrayList<>(repository.recentTrend(6));
                    Collections.reverse(trend);
                    title = "近6个月销售趋势";
                    png = renderLineTrend(title, trend);
                }
                case KPI_CARD -> {
                    List<RegionSummary> rows = repository.summarizeByRegion(year, mon, regionKey);
                    BigDecimal total = rows.stream().map(RegionSummary::totalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
                    long orders = rows.stream().mapToLong(RegionSummary::orderCount).sum();
                    List<ProductRank> tops = repository.topProducts(year, mon, regionKey, 1);
                    String topName = tops.isEmpty() ? "-" : tops.get(0).productName();
                    title = month + " " + regionKey + " KPI 摘要卡";
                    png = renderKpiCard(title, total, orders, rows.size(), topName);
                }
                default -> {
                    List<RegionSummary> rows = repository.summarizeByRegion(year, mon, regionKey);
                    if (rows.isEmpty()) {
                        return "指定条件下无销售数据，无法生成图表。";
                    }
                    title = month + " " + regionKey + " 区域销售额对比";
                    png = renderBarRegion(title, rows);
                }
            }
            String meta = "{\"month\":\"" + month + "\",\"region\":\"" + regionKey
                    + "\",\"chartType\":\"" + type.name() + "\"}";
            ArtifactView view = storage.save(
                    ArtifactStorageService.KIND_PNG_CHART,
                    title,
                    safePngName(title),
                    "image/png",
                    png,
                    null,
                    meta);
            return storage.toolResultText(view);
        } catch (Exception e) {
            return "图表生成失败：" + e.getMessage();
        }
    }

    /** 供 PPT 嵌入：返回 PNG 字节，不落库。 */
    public byte[] renderBarRegionBytes(String title, List<RegionSummary> rows) throws Exception {
        return renderBarRegion(title, rows);
    }

    public byte[] renderKpiCardBytes(String title, BigDecimal total, long orders, int regions, String topProduct)
            throws Exception {
        return renderKpiCard(title, total, orders, regions, topProduct);
    }

    private ChartType parseType(String raw) {
        if (!StringUtils.hasText(raw)) {
            return ChartType.BAR_REGION;
        }
        try {
            return ChartType.valueOf(raw.trim().toUpperCase());
        } catch (Exception e) {
            return ChartType.BAR_REGION;
        }
    }

    private byte[] renderBarRegion(String title, List<RegionSummary> rows) throws Exception {
        int w = 960;
        int h = 540;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try {
            antiAlias(g);
            g.setColor(new Color(248, 250, 252));
            g.fillRect(0, 0, w, h);
            g.setFont(cnFont(28, Font.BOLD));
            g.setColor(new Color(15, 23, 42));
            g.drawString(title, 40, 48);

            int chartX = 80;
            int chartY = 90;
            int chartW = w - 140;
            int chartH = h - 160;
            g.setColor(Color.WHITE);
            g.fillRoundRect(chartX - 20, chartY - 20, chartW + 40, chartH + 60, 16, 16);

            BigDecimal max = rows.stream().map(RegionSummary::totalAmount).max(BigDecimal::compareTo).orElse(BigDecimal.ONE);
            if (max.compareTo(BigDecimal.ZERO) <= 0) {
                max = BigDecimal.ONE;
            }
            int n = rows.size();
            int gap = 24;
            int barW = Math.max(40, (chartW - gap * (n + 1)) / Math.max(n, 1));
            Color[] palette = {
                    new Color(37, 99, 235), new Color(16, 185, 129), new Color(245, 158, 11),
                    new Color(239, 68, 68), new Color(139, 92, 246)
            };
            g.setFont(cnFont(14, Font.PLAIN));
            for (int i = 0; i < n; i++) {
                RegionSummary r = rows.get(i);
                double ratio = r.totalAmount().divide(max, 4, RoundingMode.HALF_UP).doubleValue();
                int barH = (int) Math.round(chartH * ratio);
                int x = chartX + gap + i * (barW + gap);
                int y = chartY + chartH - barH;
                g.setColor(palette[i % palette.length]);
                g.fillRoundRect(x, y, barW, Math.max(barH, 2), 8, 8);
                g.setColor(new Color(51, 65, 85));
                String label = r.region();
                FontMetrics fm = g.getFontMetrics();
                g.drawString(label, x + (barW - fm.stringWidth(label)) / 2, chartY + chartH + 22);
                String val = moneyShort(r.totalAmount());
                g.drawString(val, x + (barW - fm.stringWidth(val)) / 2, y - 8);
            }
        } finally {
            g.dispose();
        }
        return toPng(img);
    }

    private byte[] renderLineTrend(String title, List<MonthTrend> trend) throws Exception {
        int w = 960;
        int h = 540;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try {
            antiAlias(g);
            g.setColor(new Color(248, 250, 252));
            g.fillRect(0, 0, w, h);
            g.setFont(cnFont(28, Font.BOLD));
            g.setColor(new Color(15, 23, 42));
            g.drawString(title, 40, 48);

            int chartX = 80;
            int chartY = 100;
            int chartW = w - 140;
            int chartH = h - 180;
            g.setColor(Color.WHITE);
            g.fillRoundRect(chartX - 20, chartY - 30, chartW + 40, chartH + 80, 16, 16);

            if (trend.isEmpty()) {
                g.setFont(cnFont(18, Font.PLAIN));
                g.drawString("暂无趋势数据", chartX, chartY + 40);
                return toPng(img);
            }
            BigDecimal max = trend.stream().map(MonthTrend::totalAmount).max(BigDecimal::compareTo).orElse(BigDecimal.ONE);
            if (max.compareTo(BigDecimal.ZERO) <= 0) {
                max = BigDecimal.ONE;
            }
            int n = trend.size();
            double stepX = n <= 1 ? 0 : (double) chartW / (n - 1);
            int[] xs = new int[n];
            int[] ys = new int[n];
            for (int i = 0; i < n; i++) {
                double ratio = trend.get(i).totalAmount().divide(max, 4, RoundingMode.HALF_UP).doubleValue();
                xs[i] = chartX + (int) Math.round(i * stepX);
                ys[i] = chartY + chartH - (int) Math.round(chartH * ratio);
            }
            g.setStroke(new BasicStroke(3f));
            g.setColor(new Color(37, 99, 235));
            for (int i = 1; i < n; i++) {
                g.draw(new Line2D.Double(xs[i - 1], ys[i - 1], xs[i], ys[i]));
            }
            g.setFont(cnFont(13, Font.PLAIN));
            g.setColor(new Color(51, 65, 85));
            for (int i = 0; i < n; i++) {
                g.fillOval(xs[i] - 5, ys[i] - 5, 10, 10);
                String m = trend.get(i).month();
                FontMetrics fm = g.getFontMetrics();
                g.drawString(m, xs[i] - fm.stringWidth(m) / 2, chartY + chartH + 28);
            }
        } finally {
            g.dispose();
        }
        return toPng(img);
    }

    private byte[] renderKpiCard(String title, BigDecimal total, long orders, int regions, String topProduct)
            throws Exception {
        int w = 960;
        int h = 540;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try {
            antiAlias(g);
            g.setColor(new Color(15, 23, 42));
            g.fillRect(0, 0, w, h);
            g.setColor(new Color(37, 99, 235));
            g.fillRect(0, 0, 12, h);
            g.setFont(cnFont(26, Font.BOLD));
            g.setColor(Color.WHITE);
            g.drawString(title, 48, 56);

            drawKpiBox(g, 48, 100, 420, 160, "销售额", money(total) + " 元");
            drawKpiBox(g, 492, 100, 420, 160, "订单数", String.valueOf(orders));
            drawKpiBox(g, 48, 300, 420, 160, "覆盖区域", regions + " 个");
            drawKpiBox(g, 492, 300, 420, 160, "TOP 产品", topProduct == null ? "-" : topProduct);
        } finally {
            g.dispose();
        }
        return toPng(img);
    }

    private void drawKpiBox(Graphics2D g, int x, int y, int w, int h, String label, String value) {
        g.setColor(new Color(30, 41, 59));
        g.fillRoundRect(x, y, w, h, 18, 18);
        g.setFont(cnFont(16, Font.PLAIN));
        g.setColor(new Color(148, 163, 184));
        g.drawString(label, x + 28, y + 48);
        g.setFont(cnFont(28, Font.BOLD));
        g.setColor(Color.WHITE);
        String v = value.length() > 18 ? value.substring(0, 18) + "…" : value;
        g.drawString(v, x + 28, y + 110);
    }

    private static void antiAlias(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }

    private static Font cnFont(int size, int style) {
        String[] candidates = {"Microsoft YaHei", "微软雅黑", "SimHei", "SansSerif"};
        for (String name : candidates) {
            Font f = new Font(name, style, size);
            if (!"Dialog".equalsIgnoreCase(f.getFamily()) || "SansSerif".equals(name)) {
                if (f.canDisplay('销') || "SansSerif".equals(name)) {
                    return f;
                }
            }
        }
        return new Font(Font.SANS_SERIF, style, size);
    }

    private static String money(BigDecimal v) {
        return v == null ? "0" : v.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String moneyShort(BigDecimal v) {
        if (v == null) {
            return "0";
        }
        if (v.compareTo(new BigDecimal("10000")) >= 0) {
            return v.divide(new BigDecimal("10000"), 1, RoundingMode.HALF_UP) + "万";
        }
        return v.setScale(0, RoundingMode.HALF_UP).toPlainString();
    }

    private static String safePngName(String title) {
        return title.replaceAll("[\\\\/:*?\"<>|\\s]", "_") + ".png";
    }

    private static byte[] toPng(BufferedImage img) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", bos);
        return bos.toByteArray();
    }
}
