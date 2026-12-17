package com.example.officeagent.controller;

import com.example.officeagent.domain.Models.ArtifactView;
import com.example.officeagent.service.ArtifactStorageService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/artifacts")
public class ArtifactController {

    private final ArtifactStorageService storage;

    public ArtifactController(ArtifactStorageService storage) {
        this.storage = storage;
    }

    @GetMapping("/{artifactNo}")
    public Map<String, Object> meta(@PathVariable String artifactNo) {
        ArtifactView view = storage.find(artifactNo)
                .orElseThrow(() -> new IllegalArgumentException("附件不存在：" + artifactNo));
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("artifactNo", view.artifactNo());
        map.put("kind", view.kind());
        map.put("title", view.title());
        map.put("fileName", view.fileName());
        map.put("mimeType", view.mimeType());
        map.put("downloadUrl", storage.downloadUrl(view.artifactNo()));
        map.put("createdAt", view.createdAt());
        return map;
    }

    @GetMapping("/{artifactNo}/download")
    public ResponseEntity<Resource> download(@PathVariable String artifactNo) throws Exception {
        ArtifactView view = storage.find(artifactNo)
                .orElseThrow(() -> new IllegalArgumentException("附件不存在：" + artifactNo));
        Path file = storage.resolveFile(view);
        if (!Files.exists(file)) {
            throw new IllegalArgumentException("文件已丢失：" + artifactNo);
        }
        String encoded = URLEncoder.encode(view.fileName(), StandardCharsets.UTF_8).replace("+", "%20");
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(view.mimeType());
        } catch (Exception e) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        boolean inline = view.mimeType() != null && view.mimeType().startsWith("image/");
        String disposition = (inline ? "inline" : "attachment") + "; filename*=UTF-8''" + encoded;
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .contentType(mediaType)
                .contentLength(Files.size(file))
                .body(new FileSystemResource(file));
    }
}
