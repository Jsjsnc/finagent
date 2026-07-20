package com.finagent.platform.integration.service;

import com.finagent.platform.integration.config.IntegrationProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class InternalServiceTokenVerifier {

    private final byte[] expectedToken;

    public InternalServiceTokenVerifier(IntegrationProperties properties) {
        this.expectedToken = properties.internalServiceToken()
                .getBytes(StandardCharsets.UTF_8);
    }

    public void requireValid(String providedToken) {
        byte[] provided = providedToken == null
                ? new byte[0]
                : providedToken.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expectedToken, provided)) {
            throw new IntegrationException(
                    "INVALID_INTERNAL_SERVICE_TOKEN",
                    HttpStatus.UNAUTHORIZED,
                    "内部服务凭证无效");
        }
    }
}
