package com.example.officeagent.service;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 专家路由：财务/法务/IT 问题切到对应人格与工具子集提示。
 */
@Service
public class ExpertRouterService {

    public enum Expert {
        GENERAL("通用办公助手", List.of("knowledgeSearch", "querySalesData", "sendEmail")),
        FINANCE("财务专家小财", List.of("knowledgeSearch", "querySalesData", "explainMetric",
                "queryCrossSystem", "submitApprovalDraft", "scanCompliance")),
        LEGAL("法务专家小律", List.of("knowledgeSearch", "diffPolicy", "scanCompliance", "polishContent")),
        IT("IT 专家小维", List.of("knowledgeSearch", "createOfficeTask", "listOfficeTasks")),
        SALES("销售运营专家", List.of("querySalesData", "generateReportPack", "generateCompareSalesPptx",
                "runAnomalyRadar", "whatIfSimulate", "generateTempBoard"));

        private final String persona;
        private final List<String> tools;

        Expert(String persona, List<String> tools) {
            this.persona = persona;
            this.tools = tools;
        }

        public String getPersona() { return persona; }
        public List<String> getTools() { return tools; }
    }

    /**
     * 根据用户消息关键词路由到对应专家人格（财务/法务/IT/销售/通用）。
     * <p>核心流程：
     * <ol>
     *   <li>消息为空则返回 GENERAL</li>
     *   <li>按毛利/合同/密码/销售等关键词匹配 Expert 枚举</li>
     *   <li>无匹配时默认 GENERAL</li>
     * </ol>
     */
    public Expert route(String userMessage) {
        if (!StringUtils.hasText(userMessage)) return Expert.GENERAL;
        String m = userMessage.toLowerCase();
        if (containsAny(m, "毛利", "回款", "报销", "发票", "成本", "财务", "应收")) return Expert.FINANCE;
        if (containsAny(m, "合同", "法务", "合规", "保密", "侵权", "条款")) return Expert.LEGAL;
        if (containsAny(m, "密码", "vpn", "电脑", "账号", "it ", "系统权限", "开户")) return Expert.IT;
        if (containsAny(m, "销售", "业绩", "ppt", "汇报", "客户", "区域", "环比")) return Expert.SALES;
        return Expert.GENERAL;
    }

    /**
     * 生成注入 Agent 系统提示的专家路由块，含人格与优先工具子集。
     * <p>核心流程：
     * <ol>
     *   <li>调用 route 确定当前 Expert</li>
     *   <li>拼接 persona 名称与 tools 列表</li>
     *   <li>提示 Agent 以专家口吻回答，非职责范围转介</li>
     * </ol>
     */
    public String promptBlock(String userMessage) {
        Expert e = route(userMessage);
        return "【专家路由】当前人格=" + e.getPersona()
                + "；优先工具子集=" + String.join("/", e.getTools())
                + "。请以该专家口吻回答，非职责范围明确转介。";
    }

    public Map<String, Object> describe(String userMessage) {
        Expert e = route(userMessage);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("expert", e.name());
        m.put("persona", e.getPersona());
        m.put("tools", e.getTools());
        return m;
    }

    private static boolean containsAny(String m, String... keys) {
        for (String k : keys) {
            if (m.contains(k.toLowerCase())) return true;
        }
        return false;
    }
}
