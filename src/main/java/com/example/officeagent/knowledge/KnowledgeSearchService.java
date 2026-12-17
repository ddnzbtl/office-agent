package com.example.officeagent.knowledge;

import com.example.officeagent.agent.RoundSideEffects;
import com.example.officeagent.config.OfficeAgentProperties;
import com.example.officeagent.domain.Citation;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 企业知识库检索服务：向量/关键词检索制度文档并返回引用来源。
 */
@Service
public class KnowledgeSearchService {

    private final KnowledgeRetriever retriever;
    private final OfficeAgentProperties properties;

    public KnowledgeSearchService(KnowledgeRetriever retriever, OfficeAgentProperties properties) {
        this.retriever = retriever;
        this.properties = properties;
    }

    /**
     * 检索企业制度知识库并返回带引用的检索结果文本。
     * <p>核心流程：
     * <ol>
     *   <li>校验 question 非空，读取配置的 topK</li>
     *   <li>委托 KnowledgeRetriever 检索 KnowledgeChunk 列表</li>
     *   <li>构建 Citation 列表写入 RoundSideEffects，格式化来源与 score 返回</li>
     * </ol>
     */
    public String search(String question) {
        if (question == null || question.isBlank()) {
            return "问题为空，请提供具体查询内容。";
        }
        int topK = properties.getKnowledge().getTopK();
        List<KnowledgeChunk> chunks = retriever.search(question, topK);
        if (chunks == null || chunks.isEmpty()) {
            RoundSideEffects.setCitations(List.of());
            return "未检索到相关制度内容（mode=" + retriever.mode() + "），请建议用户联系行政或补充知识库。";
        }
        List<Citation> citations = new ArrayList<>();
        StringBuilder sb = new StringBuilder("知识库检索结果（mode=").append(retriever.mode()).append("）：\n\n");
        int i = 1;
        for (KnowledgeChunk chunk : chunks) {
            String excerpt = chunk.content();
            if (excerpt.length() > 180) {
                excerpt = excerpt.substring(0, 180) + "…";
            }
            citations.add(new Citation(i, chunk.source(), chunk.score(), excerpt));
            sb.append("[").append(i++).append("] 来源: ").append(chunk.source())
                    .append("  score=").append(String.format("%.3f", chunk.score())).append("\n")
                    .append(chunk.content()).append("\n\n");
        }
        RoundSideEffects.setCitations(citations);
        return sb.toString().trim();
    }

    public String currentMode() {
        return retriever.mode();
    }
}
