package com.example.officeagent.service;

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
import org.springframework.web.multipart.MultipartFile;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 短语音转写：调用通义 qwen3-asr-flash（支持 Data URL，适合按住说话）。
 */
@Service
public class SpeechAsrService {

    private static final Logger log = LoggerFactory.getLogger(SpeechAsrService.class);
    private static final String ASR_URL =
            "https://dashscope.aliyuncs.com/api/v1/services/aigc/multimodal-generation/generation";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;

    public SpeechAsrService(@Value("${spring.ai.dashscope.api-key:}") String apiKey,
                            ObjectMapper objectMapper) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(15_000);
        factory.setReadTimeout(60_000);
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    /**
     * 将短语音音频转写为文本，适用于按住说话场景。
     * <p>核心流程：
     * <ol>
     *   <li>校验音频非空、API Key 已配置、时长与大小在合理范围</li>
     *   <li>解析 MIME 类型，Base64 编码为 data URL</li>
     *   <li>调用 qwen3-asr-flash 接口，提取转写文本并返回 ok/text/error</li>
     * </ol>
     */
    public Map<String, Object> transcribe(MultipartFile file) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (file == null || file.isEmpty()) {
            out.put("ok", false);
            out.put("error", "音频为空");
            return out;
        }
        if (!StringUtils.hasText(apiKey) || apiKey.contains("your") || apiKey.length() < 10) {
            out.put("ok", false);
            out.put("error", "未配置 spring.ai.dashscope.api-key，无法云端转写");
            return out;
        }
        try {
            byte[] bytes = file.getBytes();
            if (bytes.length < 256) {
                out.put("ok", false);
                out.put("error", "录音过短，请按住多说一会儿");
                return out;
            }
            if (bytes.length > 9 * 1024 * 1024) {
                out.put("ok", false);
                out.put("error", "录音过大（超过约 9MB），请缩短后重试");
                return out;
            }
            String mime = resolveMime(file);
            String dataUrl = "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(bytes);
            String text = callAsr(dataUrl);
            if (!StringUtils.hasText(text)) {
                out.put("ok", false);
                out.put("error", "未识别到有效文本，请重试并靠近麦克风清晰说话");
                return out;
            }
            out.put("ok", true);
            out.put("text", text.trim());
            out.put("mimeType", mime);
            out.put("bytes", bytes.length);
            return out;
        } catch (Exception e) {
            log.warn("ASR failed: {}", e.getMessage());
            out.put("ok", false);
            out.put("error", "转写失败：" + e.getMessage());
            return out;
        }
    }

    private String callAsr(String dataUrl) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", "qwen3-asr-flash");
        body.put("input", Map.of(
                "messages", List.of(Map.of(
                        "role", "user",
                        "content", List.of(Map.of("audio", dataUrl))
                ))
        ));
        body.put("parameters", Map.of(
                "asr_options", Map.of("enable_itn", true)
        ));

        String raw = restClient.post()
                .uri(ASR_URL)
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
        // 常见：output.choices[0].message.content[0].text
        JsonNode content = root.path("output").path("choices").path(0).path("message").path("content");
        if (content.isArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonNode n : content) {
                if (n.hasNonNull("text")) sb.append(n.get("text").asText());
                else if (n.isTextual()) sb.append(n.asText());
            }
            if (!sb.isEmpty()) return sb.toString();
        }
        if (content.isTextual()) {
            return content.asText();
        }
        // 兼容：output.text
        if (root.path("output").hasNonNull("text")) {
            return root.path("output").get("text").asText();
        }
        // 兼容 fun-asr 风格
        JsonNode transcripts = root.path("output").path("transcripts");
        if (transcripts.isArray() && !transcripts.isEmpty()) {
            return transcripts.get(0).path("text").asText("");
        }
        String msg = root.path("message").asText("");
        if (StringUtils.hasText(msg)) {
            throw new IllegalStateException(msg);
        }
        throw new IllegalStateException("ASR 响应无文本字段");
    }

    private static String resolveMime(MultipartFile file) {
        String ct = file.getContentType();
        if (StringUtils.hasText(ct) && ct.toLowerCase(Locale.ROOT).startsWith("audio/")) {
            return ct.split(";")[0].trim();
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        if (name.endsWith(".webm")) return "audio/webm";
        if (name.endsWith(".wav")) return "audio/wav";
        if (name.endsWith(".mp3")) return "audio/mpeg";
        if (name.endsWith(".m4a")) return "audio/mp4";
        if (name.endsWith(".ogg")) return "audio/ogg";
        return "audio/webm";
    }
}
