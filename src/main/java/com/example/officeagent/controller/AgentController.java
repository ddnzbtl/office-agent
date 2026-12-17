package com.example.officeagent.controller;

import com.example.officeagent.agent.OfficeAgentService;
import com.example.officeagent.agent.StreamProgress;
import com.example.officeagent.domain.AgentResponse;
import com.example.officeagent.domain.ChatRequest;
import com.example.officeagent.domain.SessionWorkspace;
import com.example.officeagent.repository.OfficeRepository;
import com.example.officeagent.service.CurrentUserService;
import com.example.officeagent.service.MultimodalParseService;
import com.example.officeagent.service.SessionWorkspaceService;
import com.example.officeagent.service.SpeechAsrService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Agent HTTP 入口（课件第四章对外暴露的「对话 / 流式可观测」API）。
 *
 * <p>同步：{@code POST /api/agent/chat} → 一次性返回含 plan/steps 的 {@link AgentResponse}。<br>
 * 流式：{@code POST /api/agent/chat/stream} → SSE 事件序
 * {@code status → plan → step* → token* → steps → result → done}。
 */
@RestController
@RequestMapping("/api/agent")
public class AgentController {

    private final OfficeAgentService officeAgentService;
    private final OfficeRepository officeRepository;
    private final MultimodalParseService multimodalParseService;
    private final SessionWorkspaceService workspaceService;
    private final SpeechAsrService speechAsrService;
    private final CurrentUserService currentUserService;
    private final Executor executor ;

    public AgentController(OfficeAgentService officeAgentService,
                           OfficeRepository officeRepository,
                           MultimodalParseService multimodalParseService,
                           SessionWorkspaceService workspaceService,
                           SpeechAsrService speechAsrService,
                           CurrentUserService currentUserService,
                           @Qualifier("sseExecutor") Executor executor) {
        this.officeAgentService = officeAgentService;
        this.officeRepository = officeRepository;
        this.multimodalParseService = multimodalParseService;
        this.workspaceService = workspaceService;
        this.speechAsrService = speechAsrService;
        this.currentUserService = currentUserService;
        this.executor = executor;
    }

    /**
     * 同步对话：适合脚本评测、管理端调试；同样会跑完整规划与 Tool 调用。
     */
    @PostMapping("/chat")
    public AgentResponse chat(@RequestBody ChatRequest request) {
        String emp = currentUserService.resolveEmpNo(request.getUserEmpNo());
        return officeAgentService.chat(request.getSessionId(), request.getMessage(), emp);
    }

    /**
     * 流式对话（第四章重点演示接口）。
     * <p>事件名与前端约定：
     * <ul>
     *   <li>{@code status} — 阶段：planning / acting / answering</li>
     *   <li>{@code plan} — {@link com.example.officeagent.domain.TaskPlan} 计划卡</li>
     *   <li>{@code step} — 单条 {@link com.example.officeagent.domain.StepLog}</li>
     *   <li>{@code token} — 答复文本片段</li>
     *   <li>{@code steps}/{@code result}/{@code done} — 收尾完整数据</li>
     * </ul>
     * 超时 180s，覆盖王牌组合任务多轮 Tool 调用。
     */
    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chatStream(@RequestBody ChatRequest request) {
        // SpringMVC中本身就提供的有 SSE：Server-Sent Events 服务器推送事件：服务器端主动向浏览器推送消息 长连接技术
        //轻量级   服务器推送消息
        SseEmitter emitter = new SseEmitter(180_000L);
        String emp = currentUserService.resolveEmpNo(request.getUserEmpNo());
        // 放到线程池：避免阻塞 Servlet 线程；SSE 在独立线程里边跑边推
        executor.execute(() -> {
            try {
                // 把四类回调接到同名 SSE 事件上
                StreamProgress progress = new StreamProgress(
                        plan -> send(emitter, "plan", plan),
                        step -> send(emitter, "step", step),
                        status -> send(emitter, "status", status),
                        token -> send(emitter, "token", token)
                );
                AgentResponse response = officeAgentService.chatStream(
                        request.getSessionId(),
                        request.getMessage(),
                        emp,
                        progress);
                // 完整 steps + 整包 result，方便前端最终对齐 / 非流式降级
                send(emitter, "steps", response.getSteps());
                send(emitter, "result", response);
                send(emitter, "done", "[DONE]");
                emitter.complete();
            } catch (Exception e) {
                try {
                    send(emitter, "error", e.getMessage() == null ? "error" : e.getMessage());
                } catch (Exception ignored) {
                }
                emitter.completeWithError(e);
            }
        });
        return emitter;
    }

    /** 发送一条命名 SSE 事件；IO 失败则中断本轮流式。 */
    private static void send(SseEmitter emitter, String name, Object data) {
        try {
            emitter.send(SseEmitter.event().name(name).data(data));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @GetMapping("/me")
    public Map<String, Object> me() {
        return currentUserService.profile();
    }

    @PostMapping("/asr")
    public Map<String, Object> asr(@RequestParam("file") MultipartFile file) {
        return speechAsrService.transcribe(file);
    }

    @PostMapping("/upload")
    public Map<String, Object> upload(@RequestParam("file") MultipartFile file,
                                      @RequestParam(required = false) String sessionId) {
        try {
            Map<String, Object> parsed = multimodalParseService.parse(file);
            Map<String, Object> out = new HashMap<>(parsed);
            out.put("ok", true);
            if (sessionId != null) {
                out.put("sessionId", sessionId);
            }
            return out;
        } catch (Exception e) {
            return Map.of("ok", false, "error", e.getMessage() == null ? "upload failed" : e.getMessage());
        }
    }

    @GetMapping("/sessions/{sessionId}/workspace")
    public SessionWorkspace workspace(@PathVariable String sessionId) {
        return workspaceService.get(sessionId);
    }

    @PutMapping("/sessions/{sessionId}/workspace")
    public SessionWorkspace updateWorkspace(@PathVariable String sessionId,
                                            @RequestBody Map<String, String> body) {
        return workspaceService.update(sessionId,
                body.get("topic"), body.get("month"), body.get("region"),
                body.get("customer"), body.get("notes"));
    }

    @DeleteMapping("/sessions/{sessionId}/workspace")
    public SessionWorkspace clearWorkspace(@PathVariable String sessionId) {
        return workspaceService.clear(sessionId);
    }

    @GetMapping("/sessions/{sessionId}/messages")
    public List<Map<String, Object>> messages(@PathVariable String sessionId,
                                              @RequestParam(defaultValue = "100") int limit) {
        return officeRepository.listMessagesBySession(sessionId, Math.min(limit, 200));
    }

    /** 当前登录用户的历史会话列表，用于切换续聊。 */
    @GetMapping("/sessions")
    public List<Map<String, Object>> sessions(@RequestParam(defaultValue = "40") int limit) {
        Map<String, Object> profile = currentUserService.profile();
        boolean admin = Boolean.TRUE.equals(profile.get("canOverrideEmpNo"));
        String emp = String.valueOf(profile.getOrDefault("empNo", ""));
        List<com.example.officeagent.domain.Models.SessionView> list = admin
                ? officeRepository.listSessions(Math.min(limit, 100))
                : officeRepository.listSessionsByUser(emp, Math.min(limit, 100));
        return list.stream().map(s -> {
            Map<String, Object> m = new HashMap<>();
            m.put("sessionId", s.sessionId());
            m.put("userEmpNo", s.userEmpNo());
            m.put("title", s.title() == null || s.title().isBlank() ? "未命名对话" : s.title());
            m.put("messageCount", s.messageCount());
            m.put("lastTools", s.lastTools());
            m.put("updatedAt", s.updatedAt() == null ? null : s.updatedAt().toString());
            return m;
        }).toList();
    }
}
