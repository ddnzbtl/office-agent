package com.example.officeagent.service;

import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 指标释义库：先讲口径再出数，防幻觉。
 */
@Service
public class MetricGlossaryService {

    private static final Map<String, String> GLOSSARY = new LinkedHashMap<>();

    static {
        GLOSSARY.put("毛利率", """
                【口径】毛利率 =（销售收入 − 销售成本）÷ 销售收入 × 100%。
                【注意】本演示库仅有销售额，无成本字段，故不能直接算出真实毛利率；
                若需出数，请先补成本数据或使用财务 ERP 接口。切勿编造。
                """);
        GLOSSARY.put("销售额", """
                【口径】销售额 = 指定期间内 sales_order.amount 合计（已付款/有效订单）。
                【维度】可按月份、区域（华东/华北/华南）、产品汇总。
                """);
        GLOSSARY.put("环比", """
                【口径】环比增长率 =（本月 − 上月）÷ 上月 × 100%。
                【注意】上月为 0 时不做除法，标注 N/A。
                """);
        GLOSSARY.put("客单价", """
                【口径】客单价 = 销售额 ÷ 订单数。
                """);
        GLOSSARY.put("回款周期", """
                【口径】回款周期 = 从开票到收款的天数中位数（需 ERP 应收模块）。
                【演示】跨系统数据源提供模拟账龄分布。
                """);
        GLOSSARY.put("人效", """
                【口径】人效 = 销售额 ÷ 销售人员数。
                """);
    }

    public String explain(String metricName) {
        if (metricName == null || metricName.isBlank()) {
            return listAll();
        }
        String key = metricName.trim();
        for (Map.Entry<String, String> e : GLOSSARY.entrySet()) {
            if (key.contains(e.getKey()) || e.getKey().contains(key)) {
                return "【指标释义】" + e.getKey() + "\n" + e.getValue().trim();
            }
        }
        return "未收录指标「" + key + "」。\n" + listAll()
                + "\n请勿编造口径；可先 knowledgeSearch 查制度，或联系财务确认。";
    }

    public String listAll() {
        StringBuilder sb = new StringBuilder("【指标释义库】已收录：\n");
        GLOSSARY.keySet().forEach(k -> sb.append("- ").append(k).append("\n"));
        return sb.toString().trim();
    }
}
