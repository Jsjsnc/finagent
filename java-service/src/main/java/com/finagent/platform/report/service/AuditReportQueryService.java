package com.finagent.platform.report.service;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.integration.service.IntegrationException;
import com.finagent.platform.report.api.AuditReportResponse;
import com.finagent.platform.report.model.AuditReportEntity;
import com.finagent.platform.report.repository.AuditReportRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AuditReportQueryService {

    private final AuditReportRepository repository;

    public AuditReportQueryService(AuditReportRepository repository) {
        this.repository = repository;
    }

    public AuditReportResponse latest(AuthenticatedActor actor, Long taskId) {
        AuditReportEntity report = repository
                .findFirstByTaskIdOrderByVersionNumberDesc(taskId)
                .filter(item -> item.getTask().getOrganization().getId()
                        .equals(actor.organizationId()))
                .orElseThrow(() -> new IntegrationException(
                        "AUDIT_REPORT_NOT_FOUND",
                        HttpStatus.NOT_FOUND,
                        "审核报告不存在：" + taskId));
        return AuditReportResponse.from(report);
    }
}
