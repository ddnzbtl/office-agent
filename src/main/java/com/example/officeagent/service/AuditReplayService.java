package com.example.officeagent.service;

import com.example.officeagent.repository.OfficeRepository;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 审计回放：按 requestId 回放整轮工具调用与产物。
 */
@Service
public class AuditReplayService {

    private final OfficeRepository repository;

    public AuditReplayService(OfficeRepository repository) {
        this.repository = repository;
    }

    public Map<String, Object> replay(String requestId) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (!StringUtils.hasText(requestId)) {
            out.put("error", "requestId 不能为空");
            return out;
        }
        String rid = requestId.trim();
        List<Map<String, Object>> events = repository.listAuditByRequestId(rid);
        out.put("requestId", rid);
        out.put("eventCount", events.size());
        out.put("events", events);
        long tools = events.stream().filter(e -> "TOOL".equals(String.valueOf(e.get("kind")))).count();
        long arts = events.stream().filter(e -> "ARTIFACT".equals(String.valueOf(e.get("kind")))).count();
        out.put("toolCount", tools);
        out.put("artifactCount", arts);
        out.put("summary", "黑匣子回放 " + rid + "：共 " + events.size() + " 条事件（工具 "
                + tools + " / 产物 " + arts + "）。");
        return out;
    }

    public String replayText(String requestId) {
        Map<String, Object> m = replay(requestId);
        if (m.containsKey("error")) return String.valueOf(m.get("error"));
        StringBuilder sb = new StringBuilder(String.valueOf(m.get("summary"))).append("\n");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> events = (List<Map<String, Object>>) m.get("events");
        if (events != null) {
            int i = 1;
            for (Map<String, Object> e : events) {
                sb.append(i++).append(". [").append(e.get("kind")).append("] ")
                        .append(e.get("name")).append(" — ")
                        .append(e.get("detail")).append(" @").append(e.get("created_at")).append("\n");
            }
        }
        if (events == null || events.isEmpty()) {
            sb.append("（无记录，请确认 requestId 是否来自本轮对话 metaLine）");
        }
        return sb.toString().trim();
    }
}
