package com.finagent.platform.operation.model;

import com.finagent.platform.identity.model.OrganizationEntity;
import com.finagent.platform.identity.model.UserEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "operation_logs")
public class OperationLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private OrganizationEntity organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private UserEntity user;

    @Column(name = "operation_type", nullable = false, length = 128)
    private String operationType;

    @Column(name = "resource_type", nullable = false, length = 64)
    private String resourceType;

    @Column(name = "resource_id", nullable = false, length = 128)
    private String resourceId;

    @Column(nullable = false, length = 32)
    private String result;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "detail_json", columnDefinition = "json")
    private Map<String, Object> detailJson;

    @Column(name = "correlation_id", length = 128)
    private String correlationId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected OperationLogEntity() {
    }

    private OperationLogEntity(
            OrganizationEntity organization,
            UserEntity user,
            String operationType,
            String resourceType,
            String resourceId,
            String result,
            Map<String, Object> detailJson,
            String correlationId) {
        this.organization = organization;
        this.user = user;
        this.operationType = operationType;
        this.resourceType = resourceType;
        this.resourceId = resourceId;
        this.result = result;
        this.detailJson = new LinkedHashMap<>(detailJson);
        this.correlationId = correlationId;
    }

    public static OperationLogEntity create(
            OrganizationEntity organization,
            UserEntity user,
            String operationType,
            String resourceType,
            String resourceId,
            String result,
            Map<String, Object> detailJson,
            String correlationId) {
        return new OperationLogEntity(
                organization,
                user,
                operationType,
                resourceType,
                resourceId,
                result,
                detailJson,
                correlationId);
    }

    public Long getId() {
        return id;
    }

    public OrganizationEntity getOrganization() {
        return organization;
    }

    public UserEntity getUser() {
        return user;
    }

    public String getOperationType() {
        return operationType;
    }

    public String getResourceType() {
        return resourceType;
    }

    public String getResourceId() {
        return resourceId;
    }

    public String getResult() {
        return result;
    }

    public Map<String, Object> getDetailJson() {
        return detailJson == null ? Map.of() : Map.copyOf(detailJson);
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
