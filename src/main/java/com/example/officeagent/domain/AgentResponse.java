package com.example.officeagent.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * Agent 单轮响应（课件第四章：Final Answer 的结构化包装）。
 *
 * <p>除面向人的 {@code answer} 外，附带可观测轨迹与 UI 所需元数据：
 * <ul>
 *   <li>{@code plan} — 显式计划卡</li>
 *   <li>{@code steps} — 工具调用轨迹（StepLog 列表）</li>
 *   <li>{@code thinking} — 思考链节点</li>
 *   <li>{@code truncated} — 是否触及 max-tool-steps 上限</li>
 *   <li>pendingWrites / citations / attachments / cards — 确认、引用、产物、内联卡片</li>
 * </ul>
 */
public class AgentResponse {

    /** 本轮请求 ID，审计与回放主键之一 */
    private String requestId;
    /** 会话 ID，对应 ChatMemory conversationId */
    private String sessionId;
    /** 面向用户的最终中文答复（整合后的 Final Answer） */
    private String answer;
    /** 本轮工具调用轨迹 */
    private List<StepLog> steps;
    /** true 表示工具步数已接近/达到上限，提示拆轮 */
    private boolean truncated;
    /** 全链路追踪 ID（MDC） */
    private String traceId;
    private List<PendingWriteAction> pendingWrites = new ArrayList<>();
    private List<Citation> citations = new ArrayList<>();
    private List<ArtifactAttachment> attachments = new ArrayList<>();
    private List<InlineCard> cards = new ArrayList<>();
    private List<ThinkingPhase> thinking = new ArrayList<>();
    private SessionWorkspace workspace;
    /** 本轮显式计划（可空：校验失败早退时可能没有） */
    private TaskPlan plan;

    public AgentResponse() {
    }

    public AgentResponse(String requestId, String sessionId, String answer, List<StepLog> steps, boolean truncated) {
        this.requestId = requestId;
        this.sessionId = sessionId;
        this.answer = answer;
        this.steps = steps;
        this.truncated = truncated;
    }

    public static AgentResponse of(String requestId, String sessionId, String answer, List<StepLog> steps) {
        return new AgentResponse(requestId, sessionId, answer, steps, false);
    }

    public String getRequestId() { return requestId; }
    public void setRequestId(String requestId) { this.requestId = requestId; }
    public String getSessionId() { return sessionId; }
    public void setSessionId(String sessionId) { this.sessionId = sessionId; }
    public String getAnswer() { return answer; }
    public void setAnswer(String answer) { this.answer = answer; }
    public List<StepLog> getSteps() { return steps; }
    public void setSteps(List<StepLog> steps) { this.steps = steps; }
    public boolean isTruncated() { return truncated; }
    public void setTruncated(boolean truncated) { this.truncated = truncated; }
    public String getTraceId() { return traceId; }
    public void setTraceId(String traceId) { this.traceId = traceId; }
    public List<PendingWriteAction> getPendingWrites() { return pendingWrites; }
    public void setPendingWrites(List<PendingWriteAction> pendingWrites) {
        this.pendingWrites = pendingWrites == null ? new ArrayList<>() : pendingWrites;
    }
    public List<Citation> getCitations() { return citations; }
    public void setCitations(List<Citation> citations) {
        this.citations = citations == null ? new ArrayList<>() : citations;
    }
    public List<ArtifactAttachment> getAttachments() { return attachments; }
    public void setAttachments(List<ArtifactAttachment> attachments) {
        this.attachments = attachments == null ? new ArrayList<>() : attachments;
    }
    public List<InlineCard> getCards() { return cards; }
    public void setCards(List<InlineCard> cards) {
        this.cards = cards == null ? new ArrayList<>() : cards;
    }
    public List<ThinkingPhase> getThinking() { return thinking; }
    public void setThinking(List<ThinkingPhase> thinking) {
        this.thinking = thinking == null ? new ArrayList<>() : thinking;
    }
    public SessionWorkspace getWorkspace() { return workspace; }
    public void setWorkspace(SessionWorkspace workspace) { this.workspace = workspace; }
    public TaskPlan getPlan() { return plan; }
    public void setPlan(TaskPlan plan) { this.plan = plan; }
}
