package com.example.officeagent.knowledge.milvus;

import com.example.officeagent.config.OfficeAgentProperties;
import io.milvus.client.MilvusServiceClient;
import io.milvus.param.ConnectParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(prefix = "office-agent.knowledge", name = "mode", havingValue = "milvus")
public class MilvusConfig {

    @Bean(destroyMethod = "close")
    MilvusServiceClient milvusServiceClient(OfficeAgentProperties properties) {
        return new MilvusServiceClient(ConnectParam.newBuilder()
                .withHost(properties.getMilvus().getHost())
                .withPort(properties.getMilvus().getPort())
                .build());
    }
}
