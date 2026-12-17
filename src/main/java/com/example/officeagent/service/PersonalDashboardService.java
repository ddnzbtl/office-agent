package com.example.officeagent.service;

import com.example.officeagent.agent.RequestContext;
import com.example.officeagent.agent.RoundSideEffects;
import com.example.officeagent.domain.InlineCard;
import com.example.officeagent.domain.Models.RegionSummary;
import com.example.officeagent.repository.OfficeRepository;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 自然语言取数看板：一句话生成临时图表配置，可收藏到个人 Dashboard。
 */
@Service
public class PersonalDashboardService {

    private final OfficeRepository repository;
    private final Map<String, List<Map<String, Object>>> favorites = new ConcurrentHashMap<>();

    public PersonalDashboardService(OfficeRepository repository) {
        this.repository = repository;
    }

    /**
     * 根据自然语言查询一句话生成临时图表看板配置。
     * <p>核心流程：
     * <ol>
     *   <li>从 nlQuery 关键词推断 chartType（区域柱/趋势线/客户/产品）</li>
     *   <li>从 repository 取对应数据点组装 points 列表</li>
     *   <li>生成 boardId，推送 InlineCard 并返回看板 Map</li>
     * </ol>
     */
    public Map<String, Object> generateBoard(String nlQuery, String month) {
        String q = nlQuery == null ? "" : nlQuery;
        String m = (month != null && month.matches("\\d{4}-\\d{2}")) ? month : "2026-07";
        String[] p = m.split("-");
        int year = Integer.parseInt(p[0]);
        int mon = Integer.parseInt(p[1]);

        String chartType = "BAR_REGION";
        if (q.contains("趋势") || q.contains("折线")) chartType = "LINE_TREND";
        else if (q.contains("客户") || q.contains("TOP")) chartType = "BAR_CUSTOMER";
        else if (q.contains("产品")) chartType = "BAR_PRODUCT";

        List<Map<String, Object>> points = new ArrayList<>();
        if ("LINE_TREND".equals(chartType)) {
            repository.recentTrend(6).forEach(t -> {
                Map<String, Object> pt = new LinkedHashMap<>();
                pt.put("label", t.month());
                pt.put("value", t.totalAmount());
                points.add(pt);
            });
        } else if ("BAR_CUSTOMER".equals(chartType)) {
            repository.topCustomers(year, mon, 8).forEach(r -> {
                Map<String, Object> pt = new LinkedHashMap<>();
                pt.put("label", r.get("customer_name"));
                pt.put("value", r.get("total_amount"));
                points.add(pt);
            });
        } else if ("BAR_PRODUCT".equals(chartType)) {
            repository.topProducts(year, mon, "全国", 8).forEach(r -> {
                Map<String, Object> pt = new LinkedHashMap<>();
                pt.put("label", r.productName());
                pt.put("value", r.totalAmount());
                points.add(pt);
            });
        } else {
            List<RegionSummary> rows = repository.summarizeByRegion(year, mon, "全国");
            rows.forEach(r -> {
                Map<String, Object> pt = new LinkedHashMap<>();
                pt.put("label", r.region());
                pt.put("value", r.totalAmount());
                points.add(pt);
            });
        }

        String id = "board-" + UUID.randomUUID().toString().substring(0, 8);
        Map<String, Object> board = new LinkedHashMap<>();
        board.put("id", id);
        board.put("title", StringUtils.hasText(q) ? q : "临时看板");
        board.put("month", m);
        board.put("chartType", chartType);
        board.put("points", points);
        RoundSideEffects.addCard(new InlineCard("KPI", "临时看板 · " + board.get("title")));
        return board;
    }

    public String generateBoardText(String nlQuery, String month) {
        Map<String, Object> b = generateBoard(nlQuery, month);
        StringBuilder sb = new StringBuilder("【自然语言看板】").append(b.get("title")).append("\n");
        sb.append("图表类型：").append(b.get("chartType")).append(" · 月份 ").append(b.get("month")).append("\n");
        sb.append("看板ID：").append(b.get("id")).append("（可调用 favoriteDashboard 收藏）\n");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> points = (List<Map<String, Object>>) b.get("points");
        if (points != null) {
            for (Map<String, Object> pt : points) {
                sb.append("- ").append(pt.get("label")).append("：").append(pt.get("value")).append("\n");
            }
        }
        return sb.toString().trim();
    }

    /**
     * 将看板收藏到当前用户的个人 Dashboard（内存存储，最多 20 张）。
     * <p>核心流程：
     * <ol>
     *   <li>取当前工号，构造 card（id、title、chartType、pointsJson、savedAt）</li>
     *   <li>插入 favorites 列表头部</li>
     *   <li>超出 20 张时截断旧记录</li>
     * </ol>
     */
    public String favorite(String boardId, String title, String chartType, String pointsJson) {
        String emp = RequestContext.userEmpNo() == null ? "E0001" : RequestContext.userEmpNo();
        Map<String, Object> card = new LinkedHashMap<>();
        card.put("id", StringUtils.hasText(boardId) ? boardId : "board-" + UUID.randomUUID().toString().substring(0, 8));
        card.put("title", StringUtils.hasText(title) ? title : "收藏看板");
        card.put("chartType", chartType);
        card.put("pointsJson", pointsJson);
        card.put("savedAt", System.currentTimeMillis());
        favorites.computeIfAbsent(emp, k -> new ArrayList<>()).add(0, card);
        List<Map<String, Object>> list = favorites.get(emp);
        if (list.size() > 20) {
            list.subList(20, list.size()).clear();
        }
        return "已收藏到个人 Dashboard（工号 " + emp + "），当前共 " + list.size() + " 张。可打开 /m 或 /command-center 查看。";
    }

    public List<Map<String, Object>> listFavorites(String empNo) {
        String emp = StringUtils.hasText(empNo) ? empNo : (RequestContext.userEmpNo() == null ? "E0001" : RequestContext.userEmpNo());
        return new ArrayList<>(favorites.getOrDefault(emp, List.of()));
    }
}
