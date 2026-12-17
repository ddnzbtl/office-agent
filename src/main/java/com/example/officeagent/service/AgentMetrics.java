package com.example.officeagent.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
public class AgentMetrics {

    private final Counter chatRequests;
    private final Counter chatErrors;
    private final Timer chatLatency;
    private final Counter toolInvocations;
    private final Counter writeConfirms;
    private final MeterRegistry registry;

    public AgentMetrics(MeterRegistry registry) {
        this.registry = registry;
        this.chatRequests = Counter.builder("office_agent_chat_requests_total")
                .description("Agent chat rounds").register(registry);
        this.chatErrors = Counter.builder("office_agent_chat_errors_total")
                .description("Agent chat errors").register(registry);
        this.chatLatency = Timer.builder("office_agent_chat_latency")
                .description("Agent chat latency").register(registry);
        this.toolInvocations = Counter.builder("office_agent_tool_invocations_total")
                .description("Tool invocations").tag("tool", "all").register(registry);
        this.writeConfirms = Counter.builder("office_agent_write_confirm_blocks_total")
                .description("Write ops blocked waiting confirm").register(registry);
    }

    public void recordChat(long durationMs, boolean success, int toolSteps) {
        chatRequests.increment();
        chatLatency.record(durationMs, TimeUnit.MILLISECONDS);
        if (!success) {
            chatErrors.increment();
        }
        if (toolSteps > 0) {
            toolInvocations.increment(toolSteps);
        }
    }

    public void recordTool(String toolName) {
        Counter.builder("office_agent_tool_by_name_total")
                .tag("tool", toolName == null ? "unknown" : toolName)
                .register(registry)
                .increment();
    }

    public void recordWriteConfirmBlock() {
        writeConfirms.increment();
    }
}
