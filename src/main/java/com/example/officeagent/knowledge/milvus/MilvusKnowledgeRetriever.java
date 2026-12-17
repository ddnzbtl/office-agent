package com.example.officeagent.knowledge.milvus;

import com.example.officeagent.config.OfficeAgentProperties;
import com.example.officeagent.knowledge.KnowledgeChunk;
import com.example.officeagent.knowledge.KnowledgeRetriever;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Component
@Order(20)
@ConditionalOnProperty(prefix = "office-agent.knowledge", name = "mode", havingValue = "milvus")
public class MilvusKnowledgeRetriever implements KnowledgeRetriever, ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(MilvusKnowledgeRetriever.class);
    private static final Pattern SPLIT = Pattern.compile("\\n\\s*\\n");

    private final OfficeMilvusStore store;
    private final EmbeddingModel embeddingModel;
    private final OfficeAgentProperties properties;
    private volatile boolean ready;

    public MilvusKnowledgeRetriever(OfficeMilvusStore store,
                                    EmbeddingModel embeddingModel,
                                    OfficeAgentProperties properties) {
        this.store = store;
        this.embeddingModel = embeddingModel;
        this.properties = properties;
    }

    @Override
    public String mode() {
        return "milvus";
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            store.ensureCollection();
            ingestIfNeeded();
            ready = true;
            log.info("Milvus 知识库就绪 collection={}", store.collection());
        } catch (Exception e) {
            ready = false;
            log.error("Milvus 知识库初始化失败，将在检索时返回错误提示: {}", e.getMessage());
        }
    }

    @Override
    public List<KnowledgeChunk> search(String question, int topK) {
        if (!ready) {
            return List.of(new KnowledgeChunk("milvus-error",
                    "Milvus 未就绪，请检查服务或改回 office-agent.knowledge.mode=memory", 0));
        }
        float[] vector = embeddingModel.embed(question);
        List<Float> query = toFloatList(vector);
        double minScore = properties.getKnowledge().getMinScore();
        return store.search(query, topK).stream()
                .filter(h -> h.score() >= minScore)
                .map(h -> new KnowledgeChunk(h.source(), h.content(), h.score()))
                .toList();
    }

    private void ingestIfNeeded() throws Exception {
        // 简化策略：每次启动都重新确保集合；若集合已有数据则跳过（通过一次探测搜索）
        // 课堂演示可删 collection 后重启以重建
        Resource[] resources = new PathMatchingResourcePatternResolver()
                .getResources("classpath:knowledge/*.md");
        List<String> contents = new ArrayList<>();
        List<String> sources = new ArrayList<>();
        List<List<Float>> vectors = new ArrayList<>();

        for (Resource resource : resources) {
            String text = StreamUtils.copyToString(resource.getInputStream(), StandardCharsets.UTF_8);
            String source = resource.getFilename() == null ? "unknown" : resource.getFilename();
            for (String paragraph : SPLIT.split(text.trim())) {
                String p = paragraph.trim();
                if (p.length() < 20) {
                    continue;
                }
                if (p.length() > 1800) {
                    p = p.substring(0, 1800);
                }
                float[] emb = embeddingModel.embed(p);
                contents.add(p);
                sources.add(source);
                vectors.add(toFloatList(emb));
            }
        }
        if (!contents.isEmpty()) {
            // 为避免重复无限插入：仅在集合为空时插入。用 hasCollection+粗略判断。
            // 这里采用「每次启动插入」会膨胀；改为先 drop 不适合生产。
            // 课堂策略：collection 名带版本，或手动清理。首次插入即可。
            try {
                var probe = store.search(vectors.get(0), 1);
                if (!probe.isEmpty()) {
                    log.info("Milvus 已有数据，跳过入库（共探测命中 {}）", probe.size());
                    return;
                }
            } catch (Exception ignored) {
                // 空集合搜索可能失败，继续插入
            }
            // 分批插入
            int batch = 16;
            for (int i = 0; i < contents.size(); i += batch) {
                int end = Math.min(i + batch, contents.size());
                store.insert(contents.subList(i, end), sources.subList(i, end), vectors.subList(i, end));
            }
            log.info("知识库入库完成，段落数={}", contents.size());
        }
    }

    private List<Float> toFloatList(float[] arr) {
        List<Float> list = new ArrayList<>(arr.length);
        for (float v : arr) {
            list.add(v);
        }
        // text-embedding-v3 常见 1024 维；若维度不一致，截断/补零到配置维
        int dim = properties.getMilvus().getVectorDim();
        if (list.size() > dim) {
            return list.subList(0, dim);
        }
        while (list.size() < dim) {
            list.add(0f);
        }
        return list;
    }
}
