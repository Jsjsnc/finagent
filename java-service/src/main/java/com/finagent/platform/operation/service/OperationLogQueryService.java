package com.finagent.platform.operation.service;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.operation.api.OperationLogResponse;
import com.finagent.platform.operation.repository.OperationLogRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class OperationLogQueryService {

    private final OperationLogRepository operationLogRepository;

    public OperationLogQueryService(
            OperationLogRepository operationLogRepository) {
        this.operationLogRepository = operationLogRepository;
    }

    public List<OperationLogResponse> list(AuthenticatedActor actor) {
        return operationLogRepository
                .findTop100ByOrganizationIdOrderByCreatedAtDesc(
                        actor.organizationId())
                .stream()
                .map(OperationLogResponse::from)
                .toList();
    }
}
