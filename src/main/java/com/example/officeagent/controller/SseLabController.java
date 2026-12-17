package com.example.officeagent.controller;

import org.apache.poi.common.usermodel.fonts.FontCharset;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * 第四章课前实验：只讲 {@link SseEmitter} / SSE，不掺 Agent / 大模型。
 *
 * <p>课堂入口页：{@code GET /learn/sse}。本 Controller 提供三个可对照接口：
 * <ul>
 *   <li>{@code /api/learn/sse/countdown} — 最简命名事件倒计时（推荐配合 EventSource）</li>
 *   <li>{@code /api/learn/sse/agent-mimic} — 模仿对话流的 plan/step/token/done（无 LLM）</li>
 *   <li>{@code /api/learn/sse/sync-wait} — 同步阻塞 JSON，用来对比「干完才回」的体感</li>
 * </ul>
 *
 * <p>教学要点（与业务 {@code /api/agent/chat/stream} 一致）：
 * <ol>
 *   <li>方法<strong>立刻</strong> {@code return emitter}，干活放到线程池；</li>
 *   <li>{@code emitter.send(SseEmitter.event().name(...).data(...))} 推一条命名事件；</li>
 *   <li>结束调 {@code complete()}，异常调 {@code completeWithError(...)}。</li>
 * </ol>
 */
@RestController
@RequestMapping("/api/learn/sse")
public class SseLabController {

    private final Executor executor;
    public SseLabController(@Qualifier("sseExecutor") Executor executor) {
        this.executor = executor;
    }



    /**
     * 最简案例：每秒推一条 {@code tick}，最后 {@code done}。
     * 浏览器可用原生 {@code EventSource} 订阅（仅 GET）。
     */
    @GetMapping(value = "/countdown", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter countdown(@RequestParam(defaultValue = "5") int seconds) {
        int total = Math.max(1, Math.min(seconds, 15));
        SseEmitter emitter = new SseEmitter(30_000L);
        executor.execute(() -> {
            try {
                send(emitter, "status", Map.of(
                        "phase", "running",
                        "message", "倒计时开始，共 " + total + " 秒"));
                for (int i = total; i >= 1; i--) {
                    Map<String, Object> tick = new LinkedHashMap<>();
                    tick.put("remain", i);
                    tick.put("message", "还剩 " + i + " 秒");
                    send(emitter, "tick", tick);
                    Thread.sleep(1000L);
                }
                send(emitter, "done", Map.of("ok", true, "message", "倒计时结束"));
                emitter.complete();
            } catch (Exception e) {
                fail(emitter, e);
            }
        });
        return emitter;
    }

    /**
     * 模仿 Agent 流式事件名（plan / step / token / result / done），数据全部写死。
     * 用来建立「看到这些 event 名 → 对照 /chat 页面」的直觉，再去读 {@code AgentController#chatStream}。
     */
    @GetMapping(value = "/agent-mimic", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter agentMimic() {
        SseEmitter emitter = new SseEmitter(60_000L);
        executor.execute(() -> {
            try {
                send(emitter, "status", Map.of("phase", "planning"));
                Thread.sleep(400L);

                Map<String, Object> plan = new LinkedHashMap<>();
                plan.put("strategy", "ReAct");
                plan.put("steps", java.util.List.of(
                        Map.of("tool", "querySalesData", "goal", "查本月销售"),
                        Map.of("tool", "generateReportPack", "goal", "生成汇报包"),
                        Map.of("tool", "sendEmail", "goal", "邮件草稿")));
                send(emitter, "plan", plan);
                send(emitter, "status", Map.of("phase", "acting"));
                Thread.sleep(500L);

                send(emitter, "step", Map.of(
                        "tool", "querySalesData", "ok", true, "costMs", 320, "summary", "全国销售额已汇总"));
                Thread.sleep(600L);
                send(emitter, "step", Map.of(
                        "tool", "generateReportPack", "ok", true, "costMs", 880, "summary", "Markdown/PPT 已就绪"));
                Thread.sleep(500L);
                send(emitter, "step", Map.of(
                        "tool", "sendEmail", "ok", true, "costMs", 120, "summary", "草稿待确认"));

                send(emitter, "status", Map.of("phase", "answering"));
                String answer = "本月全国销售已汇总，汇报包已生成，邮件草稿待你确认发送。";
                for (String chunk : chunk(answer, 6)) {
                    send(emitter, "token", chunk);
                    Thread.sleep(120L);
                }

                Map<String, Object> result = new LinkedHashMap<>();
                result.put("answer", answer);
                result.put("note", "这是实验数据，不是真实 Agent 调用");
                send(emitter, "result", result);
                send(emitter, "done", "[DONE]");
                emitter.complete();
            } catch (Exception e) {
                fail(emitter, e);
            }
        });
        return emitter;
    }

    /**
     * 对照实验：睡 N 秒后一次性返回 JSON（同步请求）。
     * 体感上「干完才说话」——用来和上面两个 SSE 接口对比。
     */
    @GetMapping("/sync-wait")
    public Map<String, Object> syncWait(@RequestParam(defaultValue = "3") int seconds) throws InterruptedException {
        int wait = Math.max(1, Math.min(seconds, 8));
        Thread.sleep(wait * 1000L);
        return Map.of(
                "ok", true,
                "waitedSeconds", wait,
                "message", "我干完了才一次性返回——中间你什么都看不见");
    }

    private static java.util.List<String> chunk(String text, int size) {
        java.util.List<String> parts = new java.util.ArrayList<>();
        for (int i = 0; i < text.length(); i += size) {
            parts.add(text.substring(i, Math.min(i + size, text.length())));
        }
        return parts;
    }

    private static void send(SseEmitter emitter, String name, Object data) throws IOException {
        emitter.send(SseEmitter.event().name(name).data(data));
    }

    private static void fail(SseEmitter emitter, Exception e) {
        try {
            emitter.send(SseEmitter.event().name("error")
                    .data(e.getMessage() == null ? "error" : e.getMessage()));
        } catch (Exception ignored) {
        }
        emitter.completeWithError(e);
    }


}
