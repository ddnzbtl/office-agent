package com.example.officeagent.agent;

import java.util.function.Consumer;

/**
 * 流式进度回调门面（课件第四章：步骤级 SSE）。
 *
 * <p>把 Agent 内部四个阶段的「可观测信号」统一成回调，由 {@code AgentController} 转成 SSE 事件名：
 * <table>
 *   <tr><th>方法</th><th>SSE event</th><th>含义</th></tr>
 *   <tr><td>{@link #plan}</td><td>{@code plan}</td><td>显式计划卡（拆解结果）</td></tr>
 *   <tr><td>{@link #step}</td><td>{@code step}</td><td>单次 Tool 调用结束（Observation 摘要）</td></tr>
 *   <tr><td>{@link #status}</td><td>{@code status}</td><td>阶段：planning / acting / answering</td></tr>
 *   <tr><td>{@link #token}</td><td>{@code token}</td><td>最终答复文本片段</td></tr>
 * </table>
 *
 * <p>非流式调用可传 {@code null}；仅要打字机效果时用 {@link #of(Consumer)}。
 */
public final class StreamProgress {

    private final Consumer<Object> onPlan;
    private final Consumer<Object> onStep;
    private final Consumer<Object> onStatus;
    private final Consumer<String> onToken;

    public StreamProgress(Consumer<Object> onPlan,
                          Consumer<Object> onStep,
                          Consumer<Object> onStatus,
                          Consumer<String> onToken) {
        this.onPlan = onPlan;
        this.onStep = onStep;
        this.onStatus = onStatus;
        this.onToken = onToken;
    }

    /** 仅绑定 token 通道的快捷工厂。 */
    public static StreamProgress of(Consumer<String> onToken) {
        return new StreamProgress(null, null, null, onToken);
    }

    /** 推送任务计划（前端渲染「执行计划」卡片）。 */
    public void plan(Object plan) {
        if (onPlan != null && plan != null) {
            onPlan.accept(plan);
        }
    }

    /** 推送单条工具步骤（前端步骤时间线追加一行）。 */
    public void step(Object step) {
        if (onStep != null && step != null) {
            onStep.accept(step);
        }
    }

    /** 推送阶段状态（planning → acting → answering）。 */
    public void status(Object status) {
        if (onStatus != null && status != null) {
            onStatus.accept(status);
        }
    }

    /** 推送答复文本片段（打字机效果）。 */
    public void token(String token) {
        if (onToken != null && token != null) {
            onToken.accept(token);
        }
    }
}
