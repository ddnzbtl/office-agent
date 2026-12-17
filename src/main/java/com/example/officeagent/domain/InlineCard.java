package com.example.officeagent.domain;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 聊天气泡内嵌交互卡片（KPI / 确认 / 附件预览等）。
 */
public class InlineCard {

    private String type;
    private String title;
    private String subtitle;
    private Map<String, Object> payload = new LinkedHashMap<>();
    private String primaryAction;
    private String primaryLabel;

    public InlineCard() {
    }

    public InlineCard(String type, String title) {
        this.type = type;
        this.title = title;
    }

    public static InlineCard kpi(String title, Map<String, Object> metrics) {
        InlineCard c = new InlineCard("KPI", title);
        c.setSubtitle("销售关键指标");
        c.setPayload(metrics);
        return c;
    }

    public static InlineCard confirm(PendingWriteAction p) {
        InlineCard c = new InlineCard("CONFIRM", p.getSubject() == null ? "待确认写操作" : p.getSubject());
        c.setSubtitle((p.getChannel() == null ? "" : p.getChannel()) + " → " + (p.getReceiver() == null ? "" : p.getReceiver()));
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("channel", p.getChannel());
        payload.put("receiver", p.getReceiver());
        payload.put("subject", p.getSubject());
        payload.put("contentPreview", p.getContentPreview());
        payload.put("attachmentRef", p.getAttachmentRef());
        payload.put("confirmHint", p.getConfirmHint());
        payload.put("toolName", p.getToolName());
        c.setPayload(payload);
        c.setPrimaryAction("CONFIRM_SEND");
        c.setPrimaryLabel("确认发送");
        return c;
    }

    public static InlineCard artifact(ArtifactAttachment a) {
        InlineCard c = new InlineCard("ARTIFACT", a.getTitle() == null ? a.getFileName() : a.getTitle());
        c.setSubtitle(a.getKind());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("artifactNo", a.getArtifactNo());
        payload.put("url", a.getUrl());
        payload.put("mimeType", a.getMimeType());
        payload.put("fileName", a.getFileName());
        payload.put("kind", a.getKind());
        c.setPayload(payload);
        c.setPrimaryAction("DOWNLOAD");
        c.setPrimaryLabel("下载 / 预览");
        return c;
    }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getSubtitle() { return subtitle; }
    public void setSubtitle(String subtitle) { this.subtitle = subtitle; }
    public Map<String, Object> getPayload() { return payload; }
    public void setPayload(Map<String, Object> payload) {
        this.payload = payload == null ? new LinkedHashMap<>() : payload;
    }
    public String getPrimaryAction() { return primaryAction; }
    public void setPrimaryAction(String primaryAction) { this.primaryAction = primaryAction; }
    public String getPrimaryLabel() { return primaryLabel; }
    public void setPrimaryLabel(String primaryLabel) { this.primaryLabel = primaryLabel; }
}
