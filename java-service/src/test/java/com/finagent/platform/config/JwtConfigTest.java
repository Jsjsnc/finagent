package com.finagent.platform.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Instant;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.jwt.JwsHeader;

class JwtConfigTest {

    private JwtEncoder encoder;
    private JwtDecoder decoder;

    @BeforeEach
    void setUp() {
        FinAgentProperties properties = properties();
        JwtConfig config = new JwtConfig();
        SecretKey secretKey = config.jwtSecretKey(properties);
        encoder = config.jwtEncoder(secretKey);
        decoder = config.jwtDecoder(secretKey, properties);
    }

    @Test
    void shouldRejectTokenFromUnexpectedIssuer() {
        String token = encode(
                "https://unexpected.test",
                Instant.now(),
                Instant.now().plusSeconds(300));

        assertThatThrownBy(() -> decoder.decode(token))
                .isInstanceOf(JwtValidationException.class)
                .hasMessageContaining("iss");
    }

    @Test
    void shouldRejectExpiredToken() {
        String token = encode(
                "https://finagent.test",
                Instant.now().minusSeconds(600),
                Instant.now().minusSeconds(300));

        assertThatThrownBy(() -> decoder.decode(token))
                .isInstanceOf(JwtValidationException.class);
    }

    private String encode(
            String issuer,
            Instant issuedAt,
            Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject("100")
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256)
                .type("JWT")
                .build();
        return encoder.encode(JwtEncoderParameters.from(header, claims))
                .getTokenValue();
    }

    private FinAgentProperties properties() {
        return new FinAgentProperties(
                new FinAgentProperties.Security(
                        "01234567890123456789012345678901",
                        "https://finagent.test",
                        60),
                new FinAgentProperties.Bootstrap(
                        false,
                        "admin",
                        "",
                        "系统管理员"),
                new FinAgentProperties.Storage(
                        Path.of("build/test-storage"),
                        20 * 1024 * 1024));
    }
}
