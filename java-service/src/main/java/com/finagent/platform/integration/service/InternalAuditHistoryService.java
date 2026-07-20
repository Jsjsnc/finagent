package com.finagent.platform.integration.service;

import com.finagent.platform.integration.api.InternalAuditHistoryResponse;
import com.finagent.platform.report.repository.AuditReportRepository;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class InternalAuditHistoryService {

    private final AuditReportRepository repository;

    public InternalAuditHistoryService(AuditReportRepository repository) {
        this.repository = repository;
    }

    public List<InternalAuditHistoryResponse> query(
            Long organizationId,
            Long excludeTaskId,
            int limit) {
        PageRequest page = PageRequest.of(0, Math.min(Math.max(limit, 1), 50));
        var reports = excludeTaskId == null
                ? repository.findAllByTaskOrganizationIdOrderByCreatedAtDesc(
                        organizationId,
                        page)
                : repository.findAllByTaskOrganizationIdAndTaskIdNotOrderByCreatedAtDesc(
                        organizationId,
                        excludeTaskId,
                        page);
        return reports.stream().map(InternalAuditHistoryResponse::from).toList();
    }
}
