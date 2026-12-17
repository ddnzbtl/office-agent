package com.example.officeagent.service;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * FAQ 自进化：高频问题沉淀为候选，人工审核后入库。
 */
@Service
public class FaqEvolutionService {

    private final Map<String, AtomicInteger> freq = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Object>> candidates = new ConcurrentHashMap<>();
    private final KnowledgeAdminService knowledgeAdminService;

    public FaqEvolutionService(KnowledgeAdminService knowledgeAdminService) {
        this.knowledgeAdminService = knowledgeAdminService;
    }

    /**
     * 观察用户提问并统计频次，高频问题自动沉淀为 FAQ 候选。
     * <p>核心流程：
     * <ol>
     *   <li>normalize 用户消息为检索 key，忽略过短内容</li>
     *   <li>freq 计数器累加，命中 ≥ 2 次时创建/更新 PENDING 候选</li>
     *   <li>记录 question 原文与 hitCount</li>
     * </ol>
     */
    public void observe(String userMessage) {
        if (!StringUtils.hasText(userMessage) || userMessage.length() < 4) return;
        String key = normalize(userMessage);
        if (key.length() < 4) return;
        freq.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet();
        int c = freq.get(key).get();
        if (c >= 2) {
            candidates.computeIfAbsent(key, k -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", "faq-" + UUID.randomUUID().toString().substring(0, 8));
                m.put("question", userMessage.length() > 120 ? userMessage.substring(0, 120) : userMessage);
                m.put("hitCount", c);
                m.put("status", "PENDING");
                return m;
            });
            candidates.get(key).put("hitCount", c);
        }
    }

    public String listCandidates() {
        List<Map<String, Object>> list = new ArrayList<>(candidates.values());
        list.sort(Comparator.comparingInt(m -> -((Number) m.getOrDefault("hitCount", 0)).intValue()));
        if (list.isEmpty()) {
            return "暂无 FAQ 候选。多轮重复提问后会自动沉淀。";
        }
        StringBuilder sb = new StringBuilder("【FAQ 候选（待人工审核）】\n");
        for (Map<String, Object> m : list) {
            sb.append("- ").append(m.get("id")).append(" ×").append(m.get("hitCount"))
                    .append(" [").append(m.get("status")).append("] ")
                    .append(m.get("question")).append("\n");
        }
        sb.append("审核入库：approveFaqCandidate(id, answerMd)");
        return sb.toString().trim();
    }

    /**
     * 审核通过 FAQ 候选并将标准答案入库知识库。
     * <p>核心流程：
     * <ol>
     *   <li>按 candidateId 查找 PENDING 候选</li>
     *   <li>组装 Markdown 格式 FAQ 文档</li>
     *   <li>调用 knowledgeAdminService.ingestText 入库，标记状态为 APPROVED</li>
     * </ol>
     */
    public String approve(String candidateId, String answerMd) {
        Map<String, Object> found = null;
        String normKey = null;
        for (Map.Entry<String, Map<String, Object>> e : candidates.entrySet()) {
            if (candidateId != null && candidateId.equals(e.getValue().get("id"))) {
                found = e.getValue();
                normKey = e.getKey();
                break;
            }
        }
        if (found == null) {
            return "未找到候选 ID：" + candidateId;
        }
        String q = String.valueOf(found.get("question"));
        String md = "# FAQ：" + q + "\n\n" + (StringUtils.hasText(answerMd) ? answerMd : "（待补充标准答案）");
        String docKey = "faq-evolved-" + candidateId;
        knowledgeAdminService.ingestText(docKey, "FAQ·" + q, md, "SYSTEM");
        found.put("status", "APPROVED");
        if (normKey != null) candidates.put(normKey, found);
        return "已审核入库知识库 docKey=" + docKey + "，下次 knowledgeSearch 可检索。";
    }

    private static String normalize(String s) {
        return s.trim().toLowerCase()
                .replaceAll("[\\s，。！？、]+", "")
                .replaceAll("帮我|请问|一下", "");
    }
}
