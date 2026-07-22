package com.finagent.platform.setting.service;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.identity.model.UserEntity;
import com.finagent.platform.identity.repository.UserRepository;
import com.finagent.platform.integration.service.IntegrationException;
import com.finagent.platform.operation.service.OperationLogService;
import com.finagent.platform.setting.api.ComplianceSettingResponse;
import com.finagent.platform.setting.api.UpdateComplianceSettingRequest;
import com.finagent.platform.setting.model.ComplianceSettingEntity;
import com.finagent.platform.setting.repository.ComplianceSettingRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ComplianceSettingService {

    private final ComplianceSettingRepository repository;
    private final UserRepository userRepository;
    private final OperationLogService operationLogService;

    public ComplianceSettingService(
            ComplianceSettingRepository repository,
            UserRepository userRepository,
            OperationLogService operationLogService) {
        this.repository = repository;
        this.userRepository = userRepository;
        this.operationLogService = operationLogService;
    }

    @Transactional(readOnly = true)
    public List<ComplianceSettingResponse> list(AuthenticatedActor actor) {
        return listForOrganization(actor.organizationId());
    }

    @Transactional(readOnly = true)
    public List<ComplianceSettingResponse> listForOrganization(Long organizationId) {
        return repository.findAllByOrganizationIdOrderBySettingKey(organizationId)
                .stream()
                .map(ComplianceSettingResponse::from)
                .toList();
    }

    @Transactional
    public ComplianceSettingResponse update(
            AuthenticatedActor actor,
            String key,
            UpdateComplianceSettingRequest request) {
        ComplianceSettingEntity setting = repository
                .findByOrganizationIdAndSettingKey(actor.organizationId(), key)
                .orElseThrow(() -> notFound("合规设置不存在：" + key));
        if (setting.getVersion() != request.expectedVersion()) {
            throw conflict("设置已被其他用户修改，请刷新后重试");
        }
        String value = request.value().strip();
        validate(setting.getValueType(), value);
        UserEntity updater = userRepository.findById(actor.userId())
                .filter(user -> user.getOrganization().getId().equals(actor.organizationId()))
                .orElseThrow(() -> notFound("当前用户不存在"));
        setting.update(value, updater);
        operationLogService.recordSuccess(
                actor,
                "COMPLIANCE_SETTING_UPDATE",
                "COMPLIANCE_SETTING",
                key,
                Map.of("value", value),
                null);
        return ComplianceSettingResponse.from(repository.saveAndFlush(setting));
    }

    private void validate(String valueType, String value) {
        try {
            if ("INTEGER".equals(valueType)) {
                if (Integer.parseInt(value) <= 0) {
                    throw new NumberFormatException();
                }
            } else if ("DECIMAL".equals(valueType)
                    && new BigDecimal(value).signum() <= 0) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException exception) {
            throw new IntegrationException(
                    "INVALID_SETTING_VALUE",
                    HttpStatus.BAD_REQUEST,
                    "设置值必须是大于 0 的" + ("INTEGER".equals(valueType) ? "整数" : "数字"));
        }
    }

    private IntegrationException notFound(String message) {
        return new IntegrationException("SETTING_NOT_FOUND", HttpStatus.NOT_FOUND, message);
    }

    private IntegrationException conflict(String message) {
        return new IntegrationException("SETTING_CONFLICT", HttpStatus.CONFLICT, message);
    }
}
