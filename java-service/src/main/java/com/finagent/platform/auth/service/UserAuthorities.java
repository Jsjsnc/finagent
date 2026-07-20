package com.finagent.platform.auth.service;

import java.util.Collection;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

public record UserAuthorities(
        Set<String> roles,
        Set<String> permissions) {

    public UserAuthorities {
        roles = immutableSortedSet(roles);
        permissions = immutableSortedSet(permissions);
    }

    public Set<String> grantedAuthorities() {
        TreeSet<String> authorities = new TreeSet<>(permissions);

        roles.stream()
                .map(role -> "ROLE_" + role)
                .forEach(authorities::add);

        return Collections.unmodifiableSet(authorities);
    }

    private static Set<String> immutableSortedSet(Collection<String> values) {
        return Collections.unmodifiableSet(new TreeSet<>(values));
    }
}
