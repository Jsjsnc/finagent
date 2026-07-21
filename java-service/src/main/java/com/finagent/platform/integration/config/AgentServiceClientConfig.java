package com.finagent.platform.integration.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class AgentServiceClientConfig {

    @Bean
    RestClient agentServiceRestClient(
            RestClient.Builder builder,
            AgentServiceClientProperties properties) {
        return builder
                .baseUrl(properties.baseUrl())
                .build();
    }
}
