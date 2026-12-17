package com.example.officeagent.service;

import com.example.officeagent.config.OfficeAgentProperties;
import com.example.officeagent.domain.Models.ArtifactView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.image.ImageModel;
import org.springframework.ai.image.ImagePrompt;
import org.springframework.ai.image.ImageResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.net.URI;

/**
 * AI 文生图服务：调用 DashScope ImageModel 生成图片并落盘为附件。
 */
@Service
public class AiImageService {

    private static final Logger log = LoggerFactory.getLogger(AiImageService.class);

    private final ObjectProvider<ImageModel> imageModelProvider;
    private final ArtifactStorageService storage;
    private final OfficeAgentProperties properties;
    private final RestClient restClient;

    public AiImageService(ObjectProvider<ImageModel> imageModelProvider,
                          ArtifactStorageService storage,
                          OfficeAgentProperties properties) {
        this.imageModelProvider = imageModelProvider;
        this.storage = storage;
        this.properties = properties;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(20_000);
        factory.setReadTimeout(120_000);
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    /**
     * 根据自然语言 prompt 生成 AI 图片并保存为可下载附件。
     * <p>核心流程：
     * <ol>
     *   <li>校验 prompt 非空，获取 ImageModel Bean（未配置则返回指引）</li>
     *   <li>截断超长 prompt，调用模型生成 URL 或 Base64 图片数据</li>
     *   <li>下载/解码字节流，以 PNG_AI 类型落盘并返回 toolResultText</li>
     * </ol>
     */
    public String generate(String prompt, String size) {
        if (!StringUtils.hasText(prompt)) {
            return "文生图提示词 prompt 不能为空。";
        }
        ImageModel imageModel = imageModelProvider.getIfAvailable();
        if (imageModel == null) {
            return "文生图不可用：未检测到 ImageModel Bean。请确认 spring-ai-alibaba DashScope 已配置 API Key，"
                    + "且支持图像模型（" + properties.getImage().getModel() + "）。";
        }

        String trimmed = prompt.trim();
        if (trimmed.length() > 800) {
            trimmed = trimmed.substring(0, 800);
        }

        try {
            ImagePrompt imagePrompt = new ImagePrompt(trimmed);
            ImageResponse response = imageModel.call(imagePrompt);
            if (response == null || response.getResult() == null || response.getResult().getOutput() == null) {
                return "文生图失败：模型未返回有效结果。";
            }
            String url = response.getResult().getOutput().getUrl();
            String b64 = response.getResult().getOutput().getB64Json();
            byte[] bytes;
            if (StringUtils.hasText(b64)) {
                bytes = java.util.Base64.getDecoder().decode(b64);
            } else if (StringUtils.hasText(url)) {
                bytes = restClient.get().uri(URI.create(url)).retrieve().body(byte[].class);
            } else {
                return "文生图失败：结果中既无 URL 也无 Base64。";
            }
            if (bytes == null || bytes.length == 0) {
                return "文生图失败：下载图片内容为空。";
            }

            String title = "AI 图：" + (trimmed.length() > 40 ? trimmed.substring(0, 40) + "…" : trimmed);
            String meta = "{\"prompt\":" + quote(trimmed)
                    + ",\"size\":" + quote(size)
                    + ",\"model\":" + quote(properties.getImage().getModel()) + "}";
            ArtifactView view = storage.save(
                    ArtifactStorageService.KIND_PNG_AI,
                    title,
                    "ai_image_" + System.currentTimeMillis() + ".png",
                    "image/png",
                    bytes,
                    null,
                    meta);
            log.info("AI 图片已落盘 artifactNo={}", view.artifactNo());
            return storage.toolResultText(view);
        } catch (Exception e) {
            log.warn("文生图失败: {}", e.getMessage());
            return "文生图失败：" + rootMessage(e)
                    + "。请检查 DashScope API Key、模型额度与网络连通性。";
        }
    }

    private static String quote(String s) {
        if (s == null) {
            return "null";
        }
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String rootMessage(Throwable e) {
        Throwable cur = e;
        while (cur.getCause() != null && cur.getCause() != cur) {
            cur = cur.getCause();
        }
        String msg = cur.getMessage();
        return msg == null || msg.isBlank() ? e.getClass().getSimpleName() : msg;
    }
}
