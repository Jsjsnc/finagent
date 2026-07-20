package com.finagent.platform.integration.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableRabbit
@EnableScheduling
public class RabbitMqConfig {

    @Bean
    TopicExchange auditExchange(IntegrationProperties properties) {
        return new TopicExchange(properties.exchange(), true, false);
    }

    @Bean
    Queue agentRequestQueue(IntegrationProperties properties) {
        return QueueBuilder.durable(properties.requestQueue()).build();
    }

    @Bean
    Queue agentResultQueue(IntegrationProperties properties) {
        return QueueBuilder.durable(properties.resultQueue()).build();
    }

    @Bean
    Binding agentRequestBinding(
            Queue agentRequestQueue,
            TopicExchange auditExchange,
            IntegrationProperties properties) {
        return BindingBuilder.bind(agentRequestQueue)
                .to(auditExchange)
                .with(properties.requestRoutingKey());
    }

    @Bean
    Binding agentResultBinding(
            Queue agentResultQueue,
            TopicExchange auditExchange,
            IntegrationProperties properties) {
        return BindingBuilder.bind(agentResultQueue)
                .to(auditExchange)
                .with(properties.resultRoutingKey());
    }

    @Bean
    MessageConverter rabbitMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
