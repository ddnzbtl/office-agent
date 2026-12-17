package com.example.officeagent.service;

import com.example.officeagent.config.OfficeAgentProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 通用视觉理解：调用通义 qwen-vl，支持普通图片描述与多轮追问。
 */
@Service
public class VisionUnderstandService {

    private static final Logger log = LoggerFactory.getLogger(VisionUnderstandService.class);
    private static final String VL_URL =
            "https://dashscope.aliyuncs.com/api/v1/services/aigc/multimodal-generation/generation";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final OfficeAgentProperties properties;

    public VisionUnderstandService(@Value("${spring.ai.dashscope.api-key:}") String apiKey,
                                   ObjectMapper objectMapper,
                                   OfficeAgentProperties properties) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.objectMapper = objectMapper;
        this.properties = properties;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(15_000);
        factory.setReadTimeout(90_000);
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    /**
     * 调用通义 qwen-vl 对图片进行视觉理解，支持自定义追问。
     * <p>核心流程：
     * <ol>
     *   <li>校验图片非空、API Key 已配置、大小 ≤ 9MB</li>
     *   <li>将图片 Base64 编码为 data URL，组装多模态请求</li>
     *   <li>调用 VL 接口解析文本，判定是否办公单据类并返回 ok/text/error</li>
     * </ol>
     */
    public Map<String, Object> understand(byte[] imageBytes, String mimeType, String question) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (imageBytes == null || imageBytes.length == 0) {
            out.put("ok", false);
            out.put("error", "图片为空");
            return out;
        }
        if (!StringUtils.hasText(apiKey) || apiKey.contains("your") || apiKey.length() < 10) {
            out.put("ok", false);
            out.put("error", "未配置 spring.ai.dashscope.api-key，无法视觉识别");
            return out;
        }
        if (imageBytes.length > 9 * 1024 * 1024) {
            out.put("ok", false);
            out.put("error", "图片过大（超过约 9MB），请压缩后重试");
            return out;
        }
        try {
            String mime = resolveMime(mimeType);
            String dataUrl = "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(imageBytes);
            String q = StringUtils.hasText(question)
                    ? question.trim()
                    : "请详细描述这张图片：主体、场景、文字（若有）、风格与可继续追问的要点。用中文回答。";
            String text = callVl(dataUrl, q);
            if (!StringUtils.hasText(text)) {
                out.put("ok", false);
                out.put("error", "未识别到有效内容，请换一张更清晰的图片");
                return out;
            }
            out.put("ok", true);
            out.put("text", text.trim());
            out.put("mimeType", mime);
            out.put("bytes", imageBytes.length);
            out.put("model", properties.getVision().getModel());
            out.put("documentLike", looksLikeOfficeDocument(text));
            return out;
        } catch (Exception e) {
            log.warn("Vision understand failed: {}", e.getMessage());
            out.put("ok", false);
            out.put("error", "视觉识别失败：" + e.getMessage());
            return out;
        }
    }

    /**
     * 视觉理解的便捷封装：成功返回描述文本，失败返回可读错误信息。
     * <p>核心流程：
     * <ol>
     *   <li>委托 understand 执行完整视觉识别流程</li>
     *   <li>ok=true 时返回 text 字段</li>
     *   <li>否则拼接 error 信息作为失败说明</li>
     * </ol>
     */
    public String describeOrError(byte[] imageBytes, String mimeType, String question) {
        Map<String, Object> r = understand(imageBytes, mimeType, question);
        if (Boolean.TRUE.equals(r.get("ok"))) {
            return String.valueOf(r.get("text"));
        }
        return "视觉识别失败：" + r.getOrDefault("error", "未知错误");
    }

    private String callVl(String dataUrl, String question) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", properties.getVision().getModel());
        body.put("input", Map.of(
                "messages", List.of(Map.of(
                        "role", "user",
                        "content", List.of(
                                Map.of("image", dataUrl),
                                Map.of("text", question)
                        )
                ))
        ));

        String raw = restClient.post()
                .uri(VL_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + apiKey)
                .body(body)
                .retrieve()
                .body(String.class);

        return extractText(raw);
    }

    private String extractText(String raw) throws Exception {
        if (!StringUtils.hasText(raw)) {
            return "";
        }
        JsonNode root = objectMapper.readTree(raw);
        JsonNode content = root.path("output").path("choices").path(0).path("message").path("content");
        if (content.isArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonNode n : content) {
                if (n.hasNonNull("text")) {
                    sb.append(n.get("text").asText());
                } else if (n.isTextual()) {
                    sb.append(n.asText());
                }
            }
            if (!sb.isEmpty()) {
                return sb.toString();
            }
        }
        if (content.isTextual()) {
            return content.asText();
        }
        if (root.path("output").hasNonNull("text")) {
            return root.path("output").get("text").asText();
        }
        String msg = root.path("message").asText("");
        if (StringUtils.hasText(msg)) {
            throw new IllegalStateException(msg);
        }
        String code = root.path("code").asText("");
        if (StringUtils.hasText(code)) {
            throw new IllegalStateException(code + ": " + root.path("message").asText(""));
        }
        throw new IllegalStateException("视觉模型响应无文本字段");
    }

    private static boolean looksLikeOfficeDocument(String text) {
        if (!StringUtils.hasText(text)) {
            return false;
        }
        String t = text.toLowerCase(Locale.ROOT);
        String[] keys = {"发票", "报销", "收据", "合同", "金额", "税率", "增值税", "审批", "单据", "价税合计"};
        int hit = 0;
        for (String k : keys) {
            if (t.contains(k.toLowerCase(Locale.ROOT))) {
                hit++;
            }
        }
        return hit >= 2;
    }

    private static String resolveMime(String mimeType) {
        if (StringUtils.hasText(mimeType) && mimeType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            return mimeType.split(";")[0].trim();
        }
        return "image/png";
    }
}
