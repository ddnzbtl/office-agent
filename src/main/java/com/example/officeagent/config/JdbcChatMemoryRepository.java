package com.example.officeagent.config;

import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;

/**
 * 基于 MySQL 的 ChatMemory 持久化（课件第四章：多轮组合任务的会话记忆）。
 * <p>同一 sessionId 重启后仍可续聊；与 Agent 侧 {@code ChatMemory.CONVERSATION_ID} 对齐。
 */
@Repository
public class JdbcChatMemoryRepository implements ChatMemoryRepository {

    private final JdbcTemplate jdbc;

    public JdbcChatMemoryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<String> findConversationIds() {
        try {
            return jdbc.queryForList("SELECT DISTINCT conversation_id FROM chat_memory ORDER BY conversation_id", String.class);
        } catch (Exception e) {
            return List.of();
        }
    }

    @Override
    public List<Message> findByConversationId(String conversationId) {
        if (conversationId == null || conversationId.isBlank()) {
            return List.of();
        }
        try {
            return jdbc.query("""
                    SELECT message_type, content FROM chat_memory
                    WHERE conversation_id = ?
                    ORDER BY id ASC
                    """, (rs, i) -> toMessage(rs.getString("message_type"), rs.getString("content")),
                    conversationId);
        } catch (Exception e) {
            return List.of();
        }
    }

    @Override
    public void saveAll(String conversationId, List<Message> messages) {
        if (conversationId == null || conversationId.isBlank() || messages == null) {
            return;
        }
        deleteByConversationId(conversationId);
        for (Message message : messages) {
        String type = message.getMessageType() == null ? "USER" : message.getMessageType().name();
            String content = message.getText() == null ? "" : message.getText();
            jdbc.update("""
                    INSERT INTO chat_memory(conversation_id, message_type, content)
                    VALUES (?,?,?)
                    """, conversationId, type, content);
        }
    }

    @Override
    public void deleteByConversationId(String conversationId) {
        if (conversationId == null || conversationId.isBlank()) {
            return;
        }
        try {
            jdbc.update("DELETE FROM chat_memory WHERE conversation_id = ?", conversationId);
        } catch (Exception ignored) {
        }
    }

    private Message toMessage(String type, String content) {
        String t = type == null ? "USER" : type.toUpperCase();
        String text = content == null ? "" : content;
        return switch (t) {
            case "ASSISTANT" -> new AssistantMessage(text);
            case "SYSTEM" -> new SystemMessage(text);
            default -> new UserMessage(text);
        };
    }
}
