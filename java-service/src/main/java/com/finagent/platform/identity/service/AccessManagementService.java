package com.finagent.platform.identity.service;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.identity.api.AccessRoleResponse;
import com.finagent.platform.identity.api.AccessUserResponse;
import com.finagent.platform.identity.api.UpdateUserRolesRequest;
import com.finagent.platform.identity.model.RoleEntity;
import com.finagent.platform.identity.model.UserEntity;
import com.finagent.platform.identity.repository.RoleRepository;
import com.finagent.platform.identity.repository.UserRepository;
import com.finagent.platform.integration.service.IntegrationException;
import com.finagent.platform.operation.service.OperationLogService;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccessManagementService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final OperationLogService operationLogService;

    public AccessManagementService(
            UserRepository userRepository,
            RoleRepository roleRepository,
            OperationLogService operationLogService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.operationLogService = operationLogService;
    }

    @Transactional(readOnly = true)
    public List<AccessUserResponse> users(AuthenticatedActor actor) {
        return userRepository.findAllByOrganizationIdOrderByCreatedAt(actor.organizationId())
                .stream()
                .map(AccessUserResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AccessRoleResponse> roles() {
        return roleRepository.findAllByOrderById().stream()
                .map(AccessRoleResponse::from)
                .toList();
    }

    @Transactional
    public AccessUserResponse updateRoles(
            AuthenticatedActor actor,
            Long userId,
            UpdateUserRolesRequest request) {
        UserEntity user = userRepository
                .findByIdAndOrganizationId(userId, actor.organizationId())
                .orElseThrow(() -> notFound("用户不存在：" + userId));
        if (user.getVersion() != request.expectedVersion()) {
            throw conflict("用户角色已被修改，请刷新后重试");
        }
        Set<String> requestedCodes = request.roleCodes().stream()
                .map(value -> value.strip().toUpperCase())
                .collect(java.util.stream.Collectors.toSet());
        List<RoleEntity> roles = roleRepository.findAllByCodeIn(requestedCodes);
        Set<String> foundCodes = roles.stream()
                .map(RoleEntity::getCode)
                .collect(java.util.stream.Collectors.toSet());
        if (!foundCodes.equals(requestedCodes)) {
            throw new IntegrationException(
                    "UNKNOWN_ROLE",
                    HttpStatus.BAD_REQUEST,
                    "包含不存在的角色代码");
        }
        user.replaceRoles(new HashSet<>(roles));
        operationLogService.recordSuccess(
                actor,
                "USER_ROLES_UPDATE",
                "USER",
                userId.toString(),
                Map.of("roleCodes", requestedCodes),
                null);
        return AccessUserResponse.from(userRepository.saveAndFlush(user));
    }

    private IntegrationException notFound(String message) {
        return new IntegrationException("ACCESS_USER_NOT_FOUND", HttpStatus.NOT_FOUND, message);
    }

    private IntegrationException conflict(String message) {
        return new IntegrationException("ACCESS_CONFLICT", HttpStatus.CONFLICT, message);
    }
}
