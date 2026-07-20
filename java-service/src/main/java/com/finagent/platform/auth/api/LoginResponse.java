package com.finagent.platform.auth.api;

public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        AuthenticatedUserResponse user) {

    public static LoginResponse bearer(
            String accessToken,
            long expiresInSeconds,
            AuthenticatedUserResponse user) {

        return new LoginResponse(
                accessToken,
                "Bearer",
                expiresInSeconds,
                user);
    }
}
