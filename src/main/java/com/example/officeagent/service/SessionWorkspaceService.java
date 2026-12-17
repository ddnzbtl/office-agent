package com.example.officeagent.service;

import com.example.officeagent.domain.SessionWorkspace;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 会话工作区：跨轮次固定主题、月份、区域等上下文，避免 Agent 重复追问。
 */
@Service
public class SessionWorkspaceService {

    private final Map<String, SessionWorkspace> store = new ConcurrentHashMap<>();

    /**
     * 获取指定会话的工作区上下文，不存在则惰性创建空工作区。
     * <p>核心流程：
     * <ol>
     *   <li>sessionId 为空时返回全新空 SessionWorkspace</li>
     *   <li>否则从内存 store 中 computeIfAbsent 获取或初始化</li>
     * </ol>
     */
    public SessionWorkspace get(String sessionId) {
        if (!StringUtils.hasText(sessionId)) {
            return new SessionWorkspace();
        }
        return store.computeIfAbsent(sessionId.trim(), SessionWorkspace::new);
    }

    /**
     * 更新会话工作区的主题与聚焦字段，仅覆盖非 null 入参。
     * <p>核心流程：
     * <ol>
     *   <li>调用 get(sessionId) 确保工作区存在</li>
     *   <li>逐字段 blankToNull 后写入 topic、focusMonth、focusRegion 等</li>
     *   <li>返回更新后的 SessionWorkspace</li>
     * </ol>
     */
    public SessionWorkspace update(String sessionId, String topic, String focusMonth,
                                   String focusRegion, String focusCustomer, String notes) {
        SessionWorkspace ws = get(sessionId);
        if (topic != null) ws.setTopic(blankToNull(topic));
        if (focusMonth != null) ws.setFocusMonth(blankToNull(focusMonth));
        if (focusRegion != null) ws.setFocusRegion(blankToNull(focusRegion));
        if (focusCustomer != null) ws.setFocusCustomer(blankToNull(focusCustomer));
        if (notes != null) ws.setNotes(blankToNull(notes));
        return ws;
    }

    /**
     * 清空指定会话的工作区上下文，重置为初始状态。
     * <p>核心流程：
     * <ol>
     *   <li>sessionId 为空时返回全新空 SessionWorkspace</li>
     *   <li>否则用新的空 SessionWorkspace 覆盖 store 中旧值</li>
     * </ol>
     */
    public SessionWorkspace clear(String sessionId) {
        if (!StringUtils.hasText(sessionId)) {
            return new SessionWorkspace();
        }
        SessionWorkspace ws = new SessionWorkspace(sessionId.trim());
        store.put(sessionId.trim(), ws);
        return ws;
    }

    private static String blankToNull(String s) {
        String t = s == null ? null : s.trim();
        return StringUtils.hasText(t) ? t : null;
    }
}
