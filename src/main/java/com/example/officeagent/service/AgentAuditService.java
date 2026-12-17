package com.example.officeagent.service;

import com.example.officeagent.config.OfficeAgentProperties;
import com.example.officeagent.domain.StepLog;
import com.example.officeagent.repository.OfficeRepository;
import com.example.officeagent.util.PiiMasker;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Agent 审计服务：持久化对话轮次、工具轨迹与外发记录。
 */
@Service
public class AgentAuditService {

    private final OfficeRepository repository;
    private final OfficeAgentProperties properties;

    public AgentAuditService(OfficeRepository repository, OfficeAgentProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    /**
     * 记录单轮 Agent 对话与用户消息、回答及工具调用轨迹。
     * <p>核心流程：
     * <ol>
     *   <li>截取 userMessage 前 40 字作为会话标题，汇总工具名</li>
     *   <li>upsertSession 更新会话，saveMessage 保存 user/assistant 消息（PII 脱敏）</li>
     *   <li>若开启 persistSteps，saveToolSteps 持久化各 StepLog</li>
     * </ol>
     */
    public void recordRound(String sessionId, String requestId, String userEmpNo,
                            String userMessage, String answer, List<StepLog> steps) {
        String title = userMessage == null ? null :
                (userMessage.length() > 40 ? userMessage.substring(0, 40) + "..." : userMessage);
        String tools = steps == null || steps.isEmpty() ? "" :
                steps.stream().map(StepLog::getToolName).distinct().collect(Collectors.joining(","));
        repository.upsertSession(sessionId, userEmpNo, title, tools);
        repository.saveMessage(sessionId, requestId, "user", mask(userMessage));
        repository.saveMessage(sessionId, requestId, "assistant", mask(answer));
        if (properties.getAudit().isPersistSteps() && steps != null && !steps.isEmpty()) {
            List<StepLog> masked = steps.stream().map(s -> new StepLog(
                    s.getToolName(),
                    mask(s.getParamsSummary()),
                    s.getDurationMs(),
                    s.isSuccess()
            )).toList();
            repository.saveToolSteps(sessionId, requestId, masked);
        }
    }

    /**
     * 记录外发渠道（邮件/飞书等）的发送尝试与结果，供审计回放。
     * <p>核心流程：
     * <ol>
     *   <li>对 receiver、subject、content 等字段执行 PII 脱敏</li>
     *   <li>repository.saveOutbound 写入 channel、status、mock 标记及请求上下文</li>
     * </ol>
     */
    public void recordOutbound(String channel, String receiverRaw, String resolved, String subject,
                               String content, String status, String sessionId, String requestId, boolean mock) {
        repository.saveOutbound(channel, mask(receiverRaw), mask(resolved), mask(subject),
                mask(content), status, sessionId, requestId, mock);
    }

    private String mask(String text) {
        if (!properties.getAudit().isMaskPii()) {
            return text;
        }
        return PiiMasker.mask(text);
    }
}
