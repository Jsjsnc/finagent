package com.finagent.platform.policy.service;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.identity.model.OrganizationEntity;
import com.finagent.platform.identity.model.UserEntity;
import com.finagent.platform.identity.repository.OrganizationRepository;
import com.finagent.platform.identity.repository.UserRepository;
import com.finagent.platform.integration.service.IntegrationException;
import com.finagent.platform.operation.service.OperationLogService;
import com.finagent.platform.policy.api.PolicyDocumentResponse;
import com.finagent.platform.policy.api.InternalPolicySnapshotResponse;
import com.finagent.platform.policy.api.PolicyVersionRequest;
import com.finagent.platform.policy.api.PolicyVersionResponse;
import com.finagent.platform.policy.model.PolicyDocumentEntity;
import com.finagent.platform.policy.model.PolicyVersionEntity;
import com.finagent.platform.policy.repository.PolicyDocumentRepository;
import com.finagent.platform.policy.repository.PolicyVersionRepository;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PolicyService {

    private final PolicyDocumentRepository documentRepository;
    private final PolicyVersionRepository versionRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final OperationLogService operationLogService;

    public PolicyService(
            PolicyDocumentRepository documentRepository,
            PolicyVersionRepository versionRepository,
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            OperationLogService operationLogService) {
        this.documentRepository = documentRepository;
        this.versionRepository = versionRepository;
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
        this.operationLogService = operationLogService;
    }

    @Transactional(readOnly = true)
    public List<PolicyDocumentResponse> list(AuthenticatedActor actor) {
        return documentRepository
                .findAllByOrganizationIdOrderByUpdatedAtDesc(actor.organizationId())
                .stream()
                .map(this::response)
                .toList();
    }

    @Transactional(readOnly = true)
    public PolicyDocumentResponse get(AuthenticatedActor actor, Long policyId) {
        return response(requiredDocument(actor.organizationId(), policyId));
    }

    @Transactional(readOnly = true)
    public List<InternalPolicySnapshotResponse> publishedSnapshots(Long organizationId) {
        return documentRepository
                .findAllByOrganizationIdAndStatusOrderByUpdatedAtDesc(
                        organizationId,
                        com.finagent.platform.policy.model.PolicyStatus.PUBLISHED)
                .stream()
                .map(document -> {
                    PolicyVersionEntity version = versionRepository
                            .findByDocumentIdAndVersionNumber(
                                    document.getId(),
                                    document.getCurrentVersionNumber())
                            .orElseThrow(() -> notFound(
                                    "制度当前版本不存在：" + document.getId()));
                    return InternalPolicySnapshotResponse.from(document, version);
                })
                .toList();
    }

    @Transactional
    public PolicyDocumentResponse create(
            AuthenticatedActor actor,
            PolicyVersionRequest request) {
        String code = request.policyCode().strip().toUpperCase();
        if (documentRepository.existsByOrganizationIdAndPolicyCode(
                actor.organizationId(), code)) {
            throw conflict("制度编号已存在：" + code);
        }
        OrganizationEntity organization = organizationRepository
                .findById(actor.organizationId())
                .orElseThrow(() -> notFound("组织不存在"));
        UserEntity user = requiredUser(actor);
        PolicyDocumentEntity document = documentRepository.saveAndFlush(
                PolicyDocumentEntity.create(
                        organization,
                        code,
                        request.title().strip(),
                        request.category().strip(),
                        request.status(),
                        user));
        versionRepository.saveAndFlush(PolicyVersionEntity.create(
                document,
                1,
                request.contentMarkdown().strip(),
                request.effectiveFrom(),
                request.expiresOn(),
                normalize(request.changeSummary()),
                user));
        operationLogService.recordSuccess(
                actor,
                "POLICY_CREATE",
                "POLICY_DOCUMENT",
                document.getId().toString(),
                Map.of("policyCode", code, "status", request.status().name()),
                null);
        return response(document);
    }

    @Transactional
    public PolicyDocumentResponse addVersion(
            AuthenticatedActor actor,
            Long policyId,
            PolicyVersionRequest request) {
        PolicyDocumentEntity document = requiredDocument(actor.organizationId(), policyId);
        UserEntity user = requiredUser(actor);
        int versionNumber = document.nextVersion(request.status());
        versionRepository.save(PolicyVersionEntity.create(
                document,
                versionNumber,
                request.contentMarkdown().strip(),
                request.effectiveFrom(),
                request.expiresOn(),
                normalize(request.changeSummary()),
                user));
        operationLogService.recordSuccess(
                actor,
                "POLICY_VERSION_CREATE",
                "POLICY_DOCUMENT",
                policyId.toString(),
                Map.of("versionNumber", versionNumber, "status", request.status().name()),
                null);
        return response(documentRepository.saveAndFlush(document));
    }

    private PolicyDocumentResponse response(PolicyDocumentEntity document) {
        List<PolicyDocumentResponse.PolicyVersionEntityView> versions = versionRepository
                .findAllByDocumentIdOrderByVersionNumberDesc(document.getId())
                .stream()
                .map(PolicyVersionResponse::from)
                .map(PolicyDocumentResponse.PolicyVersionEntityView::new)
                .toList();
        return PolicyDocumentResponse.from(document, versions);
    }

    private PolicyDocumentEntity requiredDocument(Long organizationId, Long policyId) {
        return documentRepository.findByIdAndOrganizationId(policyId, organizationId)
                .orElseThrow(() -> notFound("费用制度不存在：" + policyId));
    }

    private UserEntity requiredUser(AuthenticatedActor actor) {
        return userRepository.findById(actor.userId())
                .filter(user -> user.getOrganization().getId().equals(actor.organizationId()))
                .orElseThrow(() -> notFound("当前用户不存在"));
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private IntegrationException notFound(String message) {
        return new IntegrationException("POLICY_NOT_FOUND", HttpStatus.NOT_FOUND, message);
    }

    private IntegrationException conflict(String message) {
        return new IntegrationException("POLICY_CONFLICT", HttpStatus.CONFLICT, message);
    }
}
