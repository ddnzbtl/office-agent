package com.example.officeagent.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

/**
 * 拉长通义 DashScope HTTP 超时。
 * Agent 多轮 Tool Calling 单次链路往往超过默认十几秒，否则会出现 Request timed out。
 */
@Configuration
public class DashScopeHttpConfig {

    @Bean
    RestClientCustomizer dashScopeRestClientCustomizer(
            @Value("${office-agent.http.connect-timeout-ms:20000}") int connectTimeoutMs,
            @Value("${office-agent.http.read-timeout-ms:180000}") int readTimeoutMs) {
        return builder -> {
            SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(connectTimeoutMs);
            factory.setReadTimeout(readTimeoutMs);
            builder.requestFactory(factory);
        };
    }
}
