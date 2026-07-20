package com.finagent.platform.auth.service;

import com.finagent.platform.config.FinAgentProperties;
import com.finagent.platform.identity.model.UserEntity;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class JwtTokenService {

    private final JwtEncoder jwtEncoder;
    private final FinAgentProperties properties;

    public JwtTokenService(
            JwtEncoder jwtEncoder,
            FinAgentProperties properties) {
        this.jwtEncoder = jwtEncoder;
        this.properties = properties;
    }

    public IssuedToken issue(
            UserEntity user,
            UserAuthorities authorities) {

        Instant issuedAt = Instant.now();
        Duration lifetime = Duration.ofMinutes(
                properties.security().accessTokenMinutes());
        Instant expiresAt = issuedAt.plus(lifetime);

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.security().issuer())
                .subject(String.valueOf(user.getId()))
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim("username", user.getUsername())
                .claim("display_name", user.getDisplayName())
                .claim("organization_id", user.getOrganization().getId())
                .claim("roles", List.copyOf(authorities.roles()))
                .claim("permissions", List.copyOf(authorities.permissions()))
                .claim(
                        "authorities",
                        List.copyOf(authorities.grantedAuthorities()))
                .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256)
                .type("JWT")
                .build();

        String value = jwtEncoder.encode(
                        JwtEncoderParameters.from(header, claims))
                .getTokenValue();

        return new IssuedToken(
                value,
                lifetime.toSeconds(),
                expiresAt);
    }
}
