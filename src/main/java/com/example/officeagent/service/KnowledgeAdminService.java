package com.example.officeagent.service;

import com.example.officeagent.agent.RequestContext;
import com.example.officeagent.config.OfficeAgentProperties;
import com.example.officeagent.domain.Models.KnowledgeDocView;
import com.example.officeagent.knowledge.MemoryKnowledgeRetriever;
import com.example.officeagent.repository.OfficeRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class KnowledgeAdminService {

    private final OfficeRepository repository;
    private final OfficeAgentProperties properties;
    private final ObjectProvider<MemoryKnowledgeRetriever> memoryRetriever;

    public KnowledgeAdminService(OfficeRepository repository,
                                 OfficeAgentProperties properties,
                                 ObjectProvider<MemoryKnowledgeRetriever> memoryRetriever) {
        this.repository = repository;
        this.properties = properties;
        this.memoryRetriever = memoryRetriever;
    }

    public Map<String, Object> uploadMarkdown(MultipartFile file, String uploadedBy) throws Exception {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请上传非空 Markdown 文件");
        }
        String original = file.getOriginalFilename() == null ? "upload.md" : file.getOriginalFilename();
        if (!original.toLowerCase(Locale.ROOT).endsWith(".md")) {
            throw new IllegalArgumentException("仅支持 .md 文件");
        }
        String content = new String(file.getBytes(), StandardCharsets.UTF_8);
        if (content.isBlank()) {
            throw new IllegalArgumentException("文件内容为空");
        }
        String docKey = original.replaceAll("[\\\\/\\s]+", "_");
        String title = docKey.endsWith(".md") ? docKey.substring(0, docKey.length() - 3) : docKey;

        Path dir = Path.of(properties.getKnowledge().getUploadDir());
        Files.createDirectories(dir);
        Path target = dir.resolve(docKey);
        Files.writeString(target, content, StandardCharsets.UTF_8);

        String by = StringUtils.hasText(uploadedBy) ? uploadedBy : RequestContext.userEmpNo();
        repository.upsertKnowledgeDoc(docKey, title, content, "UPLOAD", by);

        MemoryKnowledgeRetriever retriever = memoryRetriever.getIfAvailable();
        if (retriever != null) {
            retriever.reload();
        }

        return Map.of(
                "docKey", docKey,
                "title", title,
                "chars", content.length(),
                "path", target.toAbsolutePath().toString(),
                "reloaded", retriever != null
        );
    }

    /** 文本直写入库（FAQ 进化 / 制度版本） */
    public Map<String, Object> ingestText(String docKey, String title, String contentMd, String uploadedBy) {
        if (!StringUtils.hasText(docKey) || !StringUtils.hasText(contentMd)) {
            throw new IllegalArgumentException("docKey 与内容不能为空");
        }
        String key = docKey.trim().replaceAll("[\\\\/\\s]+", "_");
        String t = StringUtils.hasText(title) ? title.trim() : key;
        String by = StringUtils.hasText(uploadedBy) ? uploadedBy : RequestContext.userEmpNo();
        repository.upsertKnowledgeDoc(key, t, contentMd, "SYSTEM", by);
        MemoryKnowledgeRetriever retriever = memoryRetriever.getIfAvailable();
        if (retriever != null) {
            retriever.reload();
        }
        return Map.of("docKey", key, "title", t, "chars", contentMd.length(), "reloaded", retriever != null);
    }

    public List<KnowledgeDocView> listDocs() {
        return repository.listKnowledgeDocs(50);
    }

    public boolean deactivate(String docKey) {
        boolean ok = repository.deactivateKnowledgeDoc(docKey);
        MemoryKnowledgeRetriever retriever = memoryRetriever.getIfAvailable();
        if (retriever != null) {
            retriever.reload();
        }
        return ok;
    }
}
