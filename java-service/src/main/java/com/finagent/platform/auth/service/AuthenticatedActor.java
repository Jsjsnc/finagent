package com.finagent.platform.auth.service;

import org.springframework.security.oauth2.jwt.Jwt;

public record AuthenticatedActor(
        Long userId,
        Long organizationId) {

    public static AuthenticatedActor from(Jwt jwt) {
        Number organizationId = jwt.getClaim("organization_id");
        if (organizationId == null) {
            throw new IllegalArgumentException(
                    "JWT 缺少 organization_id Claim");
        }
        return new AuthenticatedActor(
                Long.valueOf(jwt.getSubject()),
                organizationId.longValue());
    }
}
