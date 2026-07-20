package com.finagent.platform.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

class UserAuthoritiesTest {

    @Test
    void shouldCombineRolesAndPermissionsAsGrantedAuthorities() {
        UserAuthorities authorities = new UserAuthorities(
                Set.of("AUDITOR", "ADMIN"),
                Set.of("file:read", "file:upload"));

        assertThat(authorities.roles())
                .containsExactly("ADMIN", "AUDITOR");

        assertThat(authorities.permissions())
                .containsExactly("file:read", "file:upload");

        assertThat(authorities.grantedAuthorities())
                .containsExactly(
                        "ROLE_ADMIN",
                        "ROLE_AUDITOR",
                        "file:read",
                        "file:upload");
    }
}