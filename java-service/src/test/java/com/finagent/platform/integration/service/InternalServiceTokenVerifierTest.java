package com.finagent.platform.integration.service;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.finagent.platform.integration.config.IntegrationProperties;
import org.junit.jupiter.api.Test;

class InternalServiceTokenVerifierTest {

    @Test
    void shouldAcceptOnlyMatchingInternalToken() {
        String token = "a".repeat(32);
        InternalServiceTokenVerifier verifier =
                new InternalServiceTokenVerifier(properties(token));

        assertThatNoException()
                .isThrownBy(() -> verifier.requireValid(token));
        assertThatThrownBy(() -> verifier.requireValid("wrong-token"))
                .isInstanceOf(IntegrationException.class)
                .hasMessageContaining("凭证无效");
        assertThatThrownBy(() -> verifier.requireValid(null))
                .isInstanceOf(IntegrationException.class);
    }

    private IntegrationProperties properties(String token) {
        return new IntegrationProperties(
                token,
                "finagent.audit",
                "finagent.agent.requests",
                "finagent.agent.results",
                "audit.agent.requested.v1",
                "audit.agent.result.v1",
                1000,
                10);
    }
}
