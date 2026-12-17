package com.example.officeagent.domain;

/**
 * 会话工作区：跨轮固定主题上下文。
 */
public class SessionWorkspace {

    private String sessionId;
    private String topic;
    private String focusMonth;
    private String focusRegion;
    private String focusCustomer;
    private String notes;

    public SessionWorkspace() {
    }

    public SessionWorkspace(String sessionId) {
        this.sessionId = sessionId;
    }

    public boolean hasFocus() {
        return (topic != null && !topic.isBlank())
                || (focusMonth != null && !focusMonth.isBlank())
                || (focusRegion != null && !focusRegion.isBlank())
                || (focusCustomer != null && !focusCustomer.isBlank());
    }

    public String toPromptBlock() {
        if (!hasFocus()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("【当前会话工作区】");
        if (topic != null && !topic.isBlank()) sb.append("主题=").append(topic).append("；");
        if (focusMonth != null && !focusMonth.isBlank()) sb.append("月份=").append(focusMonth).append("；");
        if (focusRegion != null && !focusRegion.isBlank()) sb.append("区域=").append(focusRegion).append("；");
        if (focusCustomer != null && !focusCustomer.isBlank()) sb.append("客户=").append(focusCustomer).append("；");
        if (notes != null && !notes.isBlank()) sb.append("备注=").append(notes).append("；");
        sb.append("后续取数/生成材料优先使用上述上下文，用户未改口前不要随意更换。");
        return sb.toString();
    }

    public String getSessionId() { return sessionId; }
    public void setSessionId(String sessionId) { this.sessionId = sessionId; }
    public String getTopic() { return topic; }
    public void setTopic(String topic) { this.topic = topic; }
    public String getFocusMonth() { return focusMonth; }
    public void setFocusMonth(String focusMonth) { this.focusMonth = focusMonth; }
    public String getFocusRegion() { return focusRegion; }
    public void setFocusRegion(String focusRegion) { this.focusRegion = focusRegion; }
    public String getFocusCustomer() { return focusCustomer; }
    public void setFocusCustomer(String focusCustomer) { this.focusCustomer = focusCustomer; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
