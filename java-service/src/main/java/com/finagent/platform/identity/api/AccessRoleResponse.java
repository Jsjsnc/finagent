package com.finagent.platform.identity.api;

import com.finagent.platform.identity.model.RoleEntity;
import java.util.Comparator;
import java.util.List;

public record AccessRoleResponse(
        Long id,
        String code,
        String name,
        String description,
        List<PermissionResponse> permissions) {

    public static AccessRoleResponse from(RoleEntity role) {
        return new AccessRoleResponse(
                role.getId(),
                role.getCode(),
                role.getName(),
                role.getDescription(),
                role.getPermissions().stream()
                        .map(permission -> new PermissionResponse(
                                permission.getCode(),
                                permission.getName(),
                                permission.getDescription()))
                        .sorted(Comparator.comparing(PermissionResponse::code))
                        .toList());
    }

    public record PermissionResponse(
            String code,
            String name,
            String description) {
    }
}
