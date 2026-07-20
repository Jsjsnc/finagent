package com.finagent.platform.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import com.finagent.platform.config.FinAgentProperties;
import com.finagent.platform.identity.model.OrganizationEntity;
import com.finagent.platform.identity.model.UserEntity;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Set;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

class JwtTokenServiceTest {

    private static final String SECRET =
            "01234567890123456789012345678901";

    @Test
    void shouldIssueVerifiableTokenWithIdentityAndAuthorities() {
        SecretKey secretKey = new SecretKeySpec(
                SECRET.getBytes(StandardCharsets.UTF_8),
                "HmacSHA256");

        JWKSource<SecurityContext> jwkSource =
                new ImmutableSecret<>(secretKey);

        JwtEncoder encoder = new NimbusJwtEncoder(jwkSource);

        JwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

        FinAgentProperties properties = createProperties();

        UserEntity user = org.mockito.Mockito.mock(UserEntity.class);
        OrganizationEntity organization =
                org.mockito.Mockito.mock(OrganizationEntity.class);

        when(user.getId()).thenReturn(100L);
        when(user.getUsername()).thenReturn("admin");
        when(user.getDisplayName()).thenReturn("系统管理员");
        when(user.getOrganization()).thenReturn(organization);
        when(organization.getId()).thenReturn(10L);

        UserAuthorities authorities = new UserAuthorities(
                Set.of("ADMIN"),
                Set.of("file:read", "file:upload"));

        JwtTokenService service = new JwtTokenService(
                encoder,
                properties);

        Instant beforeIssue = Instant.now();

        IssuedToken issuedToken = service.issue(user, authorities);
        Jwt decoded = decoder.decode(issuedToken.value());

        assertThat(decoded.getIssuer())
                .hasToString("https://finagent.test");

        assertThat(decoded.getSubject()).isEqualTo("100");
        assertThat(decoded.getClaimAsString("username"))
                .isEqualTo("admin");
        assertThat(decoded.getClaimAsString("display_name"))
                .isEqualTo("系统管理员");

        Number organizationId =
                decoded.getClaim("organization_id");
        assertThat(organizationId.longValue()).isEqualTo(10L);

        assertThat(decoded.getClaimAsStringList("roles"))
                .containsExactly("ADMIN");

        assertThat(decoded.getClaimAsStringList("permissions"))
                .containsExactly("file:read", "file:upload");

        assertThat(decoded.getClaimAsStringList("authorities"))
                .containsExactly(
                        "ROLE_ADMIN",
                        "file:read",
                        "file:upload");

        assertThat(issuedToken.expiresInSeconds())
                .isEqualTo(3600);

        assertThat(issuedToken.expiresAt())
                .isAfter(beforeIssue.plusSeconds(3500));
    }

    private FinAgentProperties createProperties() {
        return new FinAgentProperties(
                new FinAgentProperties.Security(
                        SECRET,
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
