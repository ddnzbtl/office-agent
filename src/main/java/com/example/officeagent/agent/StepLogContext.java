package com.example.officeagent.agent;

import com.example.officeagent.domain.StepLog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 工具步骤日志上下文（课件第四章：ReAct 的 Observation 可观测化）。
 *
 * <p>Spring AI 在框架内完成 Thought→Action→Observation，业务层默认看不到每一步。
 * 本类用 <b>ThreadLocal</b> 在「当前请求线程」上收集 {@link StepLog}：
 * <ul>
 *   <li>各 {@code @Tool} 方法内调用 {@link #run} 自动计时并记录成败</li>
 *   <li>流式场景通过 {@link #setListener} 把每一步实时推给 {@link StreamProgress#step}</li>
 *   <li>轮末 {@link #getAndClear} 取出列表写入 {@code AgentResponse.steps} 与审计表</li>
 * </ul>
 *
 * <p><b>注意</b>：必须在请求结束时 {@code getAndClear} 或保证 clear，避免线程池复用串日志。
 */
public final class StepLogContext {

    /** 本轮已发生的工具调用轨迹（有序） */
    private static final ThreadLocal<List<StepLog>> STEPS = ThreadLocal.withInitial(ArrayList::new);
    /** 可选：每记一条就回调（SSE 推 step 事件） */
    private static final ThreadLocal<Consumer<StepLog>> LISTENER = new ThreadLocal<>();

    private StepLogContext() {
    }

    /** 新开一轮对话前调用：清空步骤列表与监听器。 */
    public static void start() {
        STEPS.set(new ArrayList<>());
        LISTENER.remove();
    }

    /**
     * 注册步骤监听器（通常在流式入口里设为 {@code progress::step}）。
     */
    public static void setListener(Consumer<StepLog> listener) {
        LISTENER.set(listener);
    }

    /**
     * 手动追加一条步骤（一般优先用 {@link #run} 自动包一层）。
     */
    public static void record(String toolName, String paramsSummary, long durationMs, boolean success) {
        StepLog log = new StepLog(toolName, paramsSummary, durationMs, success);
        STEPS.get().add(log);
        Consumer<StepLog> listener = LISTENER.get();
        if (listener != null) {
            try {
                listener.accept(log);
            } catch (Exception ignored) {
                // 推送失败不影响主流程（工具本身已执行完）
            }
        }
    }

    /**
     * 包装一次 Tool 执行：计时 → 成功/失败记 StepLog → 失败时原样抛出。
     * <p>Tool 类推荐写法：{@code return StepLogContext.run("querySalesData", "month="+month, () -> service.query(...));}
     */
    public static <T> T run(String toolName, String paramsSummary, Supplier<T> action) {
        long start = System.currentTimeMillis();
        try {
            T result = action.get();
            record(toolName, paramsSummary, System.currentTimeMillis() - start, true);
            return result;
        } catch (Exception e) {
            record(toolName, paramsSummary + " | error=" + e.getMessage(),
                    System.currentTimeMillis() - start, false);
            throw e;
        }
    }

    /**
     * 取出本轮全部步骤并清理 ThreadLocal（轮末由 OfficeAgentService 调用）。
     */
    public static List<StepLog> getAndClear() {
        List<StepLog> logs = new ArrayList<>(STEPS.get());
        STEPS.remove();
        LISTENER.remove();
        return Collections.unmodifiableList(logs);
    }
}
