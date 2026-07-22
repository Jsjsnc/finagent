package com.finagent.platform.setting.repository;

import com.finagent.platform.setting.model.ComplianceSettingEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ComplianceSettingRepository
        extends JpaRepository<ComplianceSettingEntity, Long> {

    List<ComplianceSettingEntity> findAllByOrganizationIdOrderBySettingKey(
            Long organizationId);

    Optional<ComplianceSettingEntity> findByOrganizationIdAndSettingKey(
            Long organizationId,
            String settingKey);
}
