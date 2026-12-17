package com.example.officeagent.config;

import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 会话记忆配置（课件第四章多步复杂任务：跨轮续聊）。
 *
 * <p>王牌口令可拆成多轮（先查数、再确认发送）。{@link MessageWindowChatMemory}
 * 按 conversationId（即 sessionId）保留最近 {@code maxMessages} 条，
 * 底层落到 {@link JdbcChatMemoryRepository}，重启不丢上下文。
 */
@Configuration
public class ChatMemoryConfig {

    @Bean
    public ChatMemory chatMemory(JdbcChatMemoryRepository jdbcChatMemoryRepository) {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(jdbcChatMemoryRepository)
                // 窗口不宜过大：既要够组合任务上下文，又要控制 Token 成本
                .maxMessages(30)
                .build();
    }
}
