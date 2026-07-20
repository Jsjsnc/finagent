package com.finagent.platform.integration.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "finagent.integration")
public record IntegrationProperties(
        @NotBlank @Size(min = 32) String internalServiceToken,
        @NotBlank String exchange,
        @NotBlank String requestQueue,
        @NotBlank String resultQueue,
        @NotBlank String requestRoutingKey,
        @NotBlank String resultRoutingKey,
        @Min(100) long outboxPollIntervalMs,
        @Min(1) int outboxMaxAttempts) {
}
