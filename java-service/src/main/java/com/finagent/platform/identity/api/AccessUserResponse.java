package com.finagent.platform.identity.api;

import com.finagent.platform.identity.model.UserEntity;
import com.finagent.platform.identity.model.RoleEntity;
import java.util.List;

public record AccessUserResponse(
        Long id,
        String username,
        String displayName,
        String email,
        String status,
        List<String> roles,
        long version) {

    public static AccessUserResponse from(UserEntity user) {
        return new AccessUserResponse(
                user.getId(),
                user.getUsername(),
                user.getDisplayName(),
                user.getEmail(),
                user.getStatus().name(),
                user.getRoles().stream().map(RoleEntity::getCode).sorted().toList(),
                user.getVersion());
    }
}
