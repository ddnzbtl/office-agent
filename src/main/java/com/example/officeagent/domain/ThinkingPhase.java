package com.example.officeagent.domain;

/**
 * Agent 思考链路可视化节点（课件第四章：把「脑内过程」外显到前端）。
 *
 * <p>常见 phase：
 * <ul>
 *   <li>{@code PLAN} — 规划（对应计划卡）</li>
 *   <li>{@code TOOL} — 选工具 / 实际调用链</li>
 *   <li>{@code VERIFY} — 校验工具结果</li>
 *   <li>{@code CONFIRM} — 是否需要用户二次确认</li>
 *   <li>{@code ERROR} — 本轮异常</li>
 * </ul>
 * status 建议：{@code done} / {@code pending} / {@code warn} / {@code error}。
 */
public class ThinkingPhase {

    /** 阶段编码，如 PLAN、TOOL */
    private String phase;
    /** 中文短标签，如「规划」「选工具」 */
    private String label;
    /** 详细说明（计划串、工具名列表等） */
    private String detail;
    /** 状态：done / pending / warn / error */
    private String status;

    public ThinkingPhase() {
    }

    public ThinkingPhase(String phase, String label, String detail, String status) {
        this.phase = phase;
        this.label = label;
        this.detail = detail;
        this.status = status;
    }

    public String getPhase() { return phase; }
    public void setPhase(String phase) { this.phase = phase; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public String getDetail() { return detail; }
    public void setDetail(String detail) { this.detail = detail; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
