package com.finagent.platform.auth.service;

import com.finagent.platform.identity.model.PermissionEntity;
import com.finagent.platform.identity.model.RoleEntity;
import com.finagent.platform.identity.model.UserEntity;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class UserAuthorityExtractor {

    public UserAuthorities extract(UserEntity user) {
        Set<String> roles = user.getRoles().stream()
                .map(RoleEntity::getCode)
                .collect(Collectors.toSet());

        Set<String> permissions = user.getRoles().stream()
                .flatMap(role -> role.getPermissions().stream())
                .map(PermissionEntity::getCode)
                .collect(Collectors.toSet());

        return new UserAuthorities(roles, permissions);
    }
}