package com.example.officeagent.integration.feishu;

import com.example.officeagent.config.OfficeAgentProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 飞书开放平台客户端（tenant_access_token + 发消息 + 建日程）。
 * mock 或未配置 appId/secret 时不发起真实 HTTP。
 */
@Component
public class FeishuOpenApiClient {

    private static final Logger log = LoggerFactory.getLogger(FeishuOpenApiClient.class);

    private final OfficeAgentProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final AtomicReference<CachedToken> tokenRef = new AtomicReference<>();

    public FeishuOpenApiClient(OfficeAgentProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.restClient = RestClient.builder()
                .baseUrl(properties.getFeishu().getApiBase())
                .build();
    }

    public boolean isRealApiReady() {
        return properties.getFeishu().isRealApiReady();
    }

    public String sendTextMessage(String openId, String text) {
        ensureReal();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("receive_id", openId);
        body.put("msg_type", "text");
        body.put("content", toJson(Map.of("text", text)));

        JsonNode resp = postJson("/open-apis/im/v1/messages?receive_id_type=open_id", body);
        assertOk(resp, "发送飞书消息");
        String messageId = resp.path("data").path("message_id").asText("unknown");
        log.info("飞书消息已发送 openId={}, messageId={}", openId, messageId);
        return messageId;
    }

    /**
     * 在指定日历创建时段事件。需配置 calendarId。
     */
    public String createCalendarEvent(String title, String startRfc3339, String endRfc3339, String description) {
        ensureReal();
        String calendarId = properties.getFeishu().getCalendarId();
        if (calendarId == null || calendarId.isBlank()) {
            throw new IllegalStateException("未配置 office-agent.feishu.calendar-id，无法调用飞书日历 API");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("summary", title);
        body.put("description", description == null ? "" : description);
        body.put("start_time", Map.of("timestamp", String.valueOf(Instant.parse(startRfc3339).getEpochSecond())));
        body.put("end_time", Map.of("timestamp", String.valueOf(Instant.parse(endRfc3339).getEpochSecond())));

        JsonNode resp = postJson("/open-apis/calendar/v4/calendars/" + calendarId + "/events", body);
        assertOk(resp, "创建飞书日程");
        return resp.path("data").path("event").path("event_id").asText("unknown");
    }

    /**
     * 拉取飞书日历事件列表（按时间戳秒）。
     */
    public List<Map<String, String>> listCalendarEvents(long startEpochSec, long endEpochSec) {
        ensureReal();
        String calendarId = properties.getFeishu().getCalendarId();
        if (calendarId == null || calendarId.isBlank()) {
            throw new IllegalStateException("未配置 office-agent.feishu.calendar-id，无法拉取飞书日历");
        }
        String path = "/open-apis/calendar/v4/calendars/" + calendarId
                + "/events?start_time=" + startEpochSec + "&end_time=" + endEpochSec + "&page_size=50";
        JsonNode resp = getJson(path);
        assertOk(resp, "查询飞书日程");
        List<Map<String, String>> list = new java.util.ArrayList<>();
        JsonNode items = resp.path("data").path("items");
        if (items.isArray()) {
            for (JsonNode item : items) {
                Map<String, String> row = new LinkedHashMap<>();
                row.put("eventId", item.path("event_id").asText(""));
                row.put("summary", item.path("summary").asText("(无主题)"));
                row.put("start", item.path("start_time").path("timestamp").asText(""));
                row.put("end", item.path("end_time").path("timestamp").asText(""));
                list.add(row);
            }
        }
        return list;
    }

    private JsonNode getJson(String path) {
        return restClient.get()
                .uri(path)
                .header("Authorization", "Bearer " + tenantAccessToken())
                .retrieve()
                .body(JsonNode.class);
    }

    private void ensureReal() {
        if (!isRealApiReady()) {
            throw new IllegalStateException("飞书真实 API 未就绪：请设置 mock-enabled=false 并配置 app-id/app-secret");
        }
    }

    private String tenantAccessToken() {
        CachedToken cached = tokenRef.get();
        long now = System.currentTimeMillis();
        if (cached != null && cached.expireAtMs() > now + 60_000) {
            return cached.token();
        }
        Map<String, Object> body = Map.of(
                "app_id", properties.getFeishu().getAppId(),
                "app_secret", properties.getFeishu().getAppSecret()
        );
        JsonNode resp = restClient.post()
                .uri("/open-apis/auth/v3/tenant_access_token/internal")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
        if (resp == null || resp.path("code").asInt(-1) != 0) {
            throw new IllegalStateException("获取 tenant_access_token 失败: " + resp);
        }
        String token = resp.path("tenant_access_token").asText();
        int expire = resp.path("expire").asInt(7200);
        tokenRef.set(new CachedToken(token, now + expire * 1000L));
        return token;
    }

    private JsonNode postJson(String path, Object body) {
        return restClient.post()
                .uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + tenantAccessToken())
                .body(body)
                .retrieve()
                .body(JsonNode.class);
    }

    private void assertOk(JsonNode resp, String action) {
        if (resp == null || resp.path("code").asInt(-1) != 0) {
            throw new IllegalStateException(action + "失败: " + resp);
        }
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private record CachedToken(String token, long expireAtMs) {
    }
}
