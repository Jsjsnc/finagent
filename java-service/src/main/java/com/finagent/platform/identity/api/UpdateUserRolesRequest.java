package com.finagent.platform.identity.api;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record UpdateUserRolesRequest(
        @NotEmpty Set<@Size(max = 64) String> roleCodes,
        @PositiveOrZero long expectedVersion) {
}
