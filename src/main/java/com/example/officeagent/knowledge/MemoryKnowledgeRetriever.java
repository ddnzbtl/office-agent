package com.example.officeagent.knowledge;

import com.example.officeagent.config.OfficeAgentProperties;
import com.example.officeagent.repository.OfficeRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;
import java.util.stream.Stream;

@Component
@ConditionalOnProperty(prefix = "office-agent.knowledge", name = "mode", havingValue = "memory", matchIfMissing = true)
public class MemoryKnowledgeRetriever implements KnowledgeRetriever {

    private static final Pattern SPLIT = Pattern.compile("\\n\\s*\\n");
    private final CopyOnWriteArrayList<Doc> documents = new CopyOnWriteArrayList<>();
    private final OfficeRepository repository;
    private final OfficeAgentProperties properties;

    public MemoryKnowledgeRetriever(OfficeRepository repository, OfficeAgentProperties properties) {
        this.repository = repository;
        this.properties = properties;
        reload();
    }

    public synchronized void reload() {
        List<Doc> docs = new ArrayList<>();
        docs.addAll(loadClasspath());
        docs.addAll(loadUploadDir());
        docs.addAll(loadDatabase());
        documents.clear();
        documents.addAll(docs);
    }

    @Override
    public String mode() {
        return "memory";
    }

    @Override
    public List<KnowledgeChunk> search(String question, int topK) {
        List<String> keywords = extractKeywords(question);
        if (keywords.isEmpty()) {
            return List.of();
        }
        List<KnowledgeChunk> scored = new ArrayList<>();
        for (Doc doc : documents) {
            for (String paragraph : doc.paragraphs()) {
                double score = 0;
                String lower = paragraph.toLowerCase(Locale.ROOT);
                int lineEnd = lower.indexOf('\n');
                String firstLine = (lineEnd > 0) ? lower.substring(0, lineEnd) : lower;

                for (String kw : keywords) {
                    String k = kw.toLowerCase(Locale.ROOT);
                    if (lower.contains(k)) {
                        score += 1.0;
                    }
                    if (firstLine.contains(k)) {
                        score += 2.0;
                    }
                }
                if (score > 0) {
                    scored.add(new KnowledgeChunk(doc.source(), paragraph, score));
                }
            }
        }
        scored.sort(Comparator.comparingDouble(KnowledgeChunk::score).reversed());
        return scored.stream().limit(Math.max(topK, 1)).toList();
    }

    private List<String> extractKeywords(String question) {
        String[] stopWords = {"的", "了", "吗", "呢", "啊", "请", "帮", "我", "想", "要", "怎么", "如何", "什么", "哪些", "是否", "可以"};
        String[] domainTerms = {"报销", "请假", "考勤", "会议", "差旅", "票据", "发票", "日程", "年假", "病假",
                "远程", "审批", "VPN", "入职", "采购", "绩效", "权限", "安全", "打印机", "工牌", "待办", "确认"};
        List<String> keywords = new ArrayList<>();
        String cleaned = question.replaceAll("[？?，,。！!；;：:\\s]+", "");
        for (String term : domainTerms) {
            if (cleaned.toUpperCase(Locale.ROOT).contains(term.toUpperCase(Locale.ROOT))) {
                keywords.add(term);
            }
        }
        for (int i = 0; i < cleaned.length() - 1; i++) {
            keywords.add(cleaned.substring(i, i + 2));
        }
        return keywords.stream().distinct().filter(k -> {
            for (String sw : stopWords) {
                if (k.equals(sw)) return false;
            }
            return k.length() >= 2;
        }).toList();
    }

    private List<Doc> loadClasspath() {
        List<Doc> docs = new ArrayList<>();
        try {
            Resource[] resources = new PathMatchingResourcePatternResolver()
                    .getResources("classpath:knowledge/*.md");
            for (Resource resource : resources) {
                String content = StreamUtils.copyToString(resource.getInputStream(), StandardCharsets.UTF_8);
                String source = resource.getFilename() == null ? "unknown" : resource.getFilename();
                docs.add(toDoc(source, content));
            }
        } catch (Exception e) {
            docs.add(new Doc("error", List.of("知识库加载失败: " + e.getMessage())));
        }
        return docs;
    }

    private List<Doc> loadUploadDir() {
        List<Doc> docs = new ArrayList<>();
        try {
            Path dir = Path.of(properties.getKnowledge().getUploadDir());
            if (!Files.isDirectory(dir)) {
                return docs;
            }
            try (Stream<Path> stream = Files.list(dir)) {
                stream.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".md"))
                        .forEach(p -> {
                            try {
                                docs.add(toDoc("upload:" + p.getFileName(), Files.readString(p, StandardCharsets.UTF_8)));
                            } catch (Exception ignored) {
                            }
                        });
            }
        } catch (Exception ignored) {
        }
        return docs;
    }

    private List<Doc> loadDatabase() {
        List<Doc> docs = new ArrayList<>();
        for (Map<String, Object> row : repository.listActiveKnowledgeContents()) {
            String key = String.valueOf(row.getOrDefault("doc_key", row.getOrDefault("DOC_KEY", "db")));
            Object content = row.get("content_md");
            if (content == null) {
                content = row.get("CONTENT_MD");
            }
            if (content != null) {
                docs.add(toDoc("db:" + key, content.toString()));
            }
        }
        return docs;
    }
            private Doc toDoc(String source, String content) {
                String[] parts = SPLIT.split(content == null ? "" : content.trim());
                List<String> paragraphs = new ArrayList<>();
                String title = "";

                for (int i = 0; i < parts.length; i++) {
                    String p = parts[i].trim();
                    if (p.isEmpty()) {
                        continue;
                    }
                    if (i == 0 && p.startsWith("#")) {
                        title = p;
                        continue;
                    }
                    if (!title.isEmpty()) {
                        paragraphs.add(title + "\n" + p);
                    } else {
                        paragraphs.add(p);
                    }
                }
                return new Doc(source, paragraphs);
            }

   

    private record Doc(String source, List<String> paragraphs) {
    }
}
