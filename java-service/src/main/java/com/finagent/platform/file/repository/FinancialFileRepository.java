package com.finagent.platform.file.repository;

import com.finagent.platform.file.model.FinancialFileEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FinancialFileRepository
        extends JpaRepository<FinancialFileEntity, Long> {

    Optional<FinancialFileEntity> findByIdAndOrganizationId(
            Long id,
            Long organizationId);

    List<FinancialFileEntity>
            findAllByOrganizationIdOrderByCreatedAtDesc(Long organizationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select f
            from FinancialFileEntity f
            where f.id = :id and f.organization.id = :organizationId
            """)
    Optional<FinancialFileEntity> findForUpdate(
            @Param("id") Long id,
            @Param("organizationId") Long organizationId);
}
