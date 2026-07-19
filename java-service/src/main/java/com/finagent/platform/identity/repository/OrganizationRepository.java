package com.finagent.platform.identity.repository;

import com.finagent.platform.identity.model.OrganizationEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrganizationRepository extends JpaRepository<OrganizationEntity, Long> {

    Optional<OrganizationEntity> findByCode(String code);
}

