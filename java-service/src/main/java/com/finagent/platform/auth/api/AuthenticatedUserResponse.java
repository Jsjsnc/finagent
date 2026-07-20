package com.finagent.platform.auth.api;

import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

public record AuthenticatedUserResponse(
        Long id,
        String username,
        String displayName,
        Long organizationId,
        Set<String> roles,
        Set<String> permissions) {

    public AuthenticatedUserResponse {
        roles = Collections.unmodifiableSet(new TreeSet<>(roles));
        permissions = Collections.unmodifiableSet(new TreeSet<>(permissions));
    }
}
