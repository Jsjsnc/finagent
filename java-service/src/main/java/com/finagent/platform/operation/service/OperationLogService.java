package com.finagent.platform.operation.service;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.identity.model.OrganizationEntity;
import com.finagent.platform.identity.model.UserEntity;
import com.finagent.platform.identity.repository.OrganizationRepository;
import com.finagent.platform.identity.repository.UserRepository;
import com.finagent.platform.operation.model.OperationLogEntity;
import com.finagent.platform.operation.repository.OperationLogRepository;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OperationLogService {

    private final OperationLogRepository operationLogRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;

    public OperationLogService(
            OperationLogRepository operationLogRepository,
            OrganizationRepository organizationRepository,
            UserRepository userRepository) {
        this.operationLogRepository = operationLogRepository;
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordSuccess(
            AuthenticatedActor actor,
            String operationType,
            String resourceType,
            String resourceId,
            Map<String, Object> detail,
            String correlationId) {
        save(
                actor,
                operationType,
                resourceType,
                resourceId,
                "SUCCESS",
                detail,
                correlationId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(
            AuthenticatedActor actor,
            String operationType,
            String resourceType,
            String resourceId,
            Map<String, Object> detail,
            String correlationId) {
        save(
                actor,
                operationType,
                resourceType,
                resourceId,
                "FAILED",
                detail,
                correlationId);
    }

    private void save(
            AuthenticatedActor actor,
            String operationType,
            String resourceType,
            String resourceId,
            String result,
            Map<String, Object> detail,
            String correlationId) {
        OrganizationEntity organization = organizationRepository
                .findById(actor.organizationId())
                .orElseThrow(() -> new IllegalStateException(
                        "Authenticated organization no longer exists"));
        UserEntity user = userRepository.findById(actor.userId())
                .orElseThrow(() -> new IllegalStateException(
                        "Authenticated user no longer exists"));
        if (!user.getOrganization().getId().equals(actor.organizationId())) {
            throw new IllegalStateException(
                    "Authenticated user and organization do not match");
        }
        operationLogRepository.save(OperationLogEntity.create(
                organization,
                user,
                operationType,
                resourceType,
                resourceId,
                result,
                detail,
                correlationId));
    }
}
