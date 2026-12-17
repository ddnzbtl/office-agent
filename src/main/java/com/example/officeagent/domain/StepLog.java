package com.example.officeagent.domain;

/**
 * 单次工具调用轨迹（课件第四章：Action / Observation 的工程落点）。
 *
 * <p>由 {@code StepLogContext.run} 在 Tool 执行前后写入：
 * 工具名、参数摘要、耗时、是否成功。最终进入 {@code AgentResponse.steps}、
 * 右侧「步骤」时间线，以及审计表，支持黑匣子回放。
 */
public class StepLog {

    /** 工具方法名，如 querySalesData / sendEmail */
    private String toolName;
    /** 参数或结果摘要（脱敏后），便于人类阅读 */
    private String paramsSummary;
    /** 本次调用耗时（毫秒） */
    private long durationMs;
    /** true=Observation 正常返回；false=抛错已记录 */
    private boolean success;

    public StepLog() {
    }

    public StepLog(String toolName, String paramsSummary, long durationMs, boolean success) {
        this.toolName = toolName;
        this.paramsSummary = paramsSummary;
        this.durationMs = durationMs;
        this.success = success;
    }

    public String getToolName() {
        return toolName;
    }

    public void setToolName(String toolName) {
        this.toolName = toolName;
    }

    public String getParamsSummary() {
        return paramsSummary;
    }

    public void setParamsSummary(String paramsSummary) {
        this.paramsSummary = paramsSummary;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(long durationMs) {
        this.durationMs = durationMs;
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }
}
