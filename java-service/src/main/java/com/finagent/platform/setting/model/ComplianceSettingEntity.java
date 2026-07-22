package com.finagent.platform.setting.model;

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
import jakarta.persistence.Version;
import java.time.Instant;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "compliance_settings")
public class ComplianceSettingEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private OrganizationEntity organization;

    @Column(name = "setting_key", nullable = false, length = 128)
    private String settingKey;

    @Column(name = "display_name", nullable = false, length = 128)
    private String displayName;

    @Column(name = "setting_value", nullable = false, length = 2000)
    private String settingValue;

    @Column(name = "value_type", nullable = false, length = 32)
    private String valueType;

    @Column(length = 500)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private UserEntity updatedBy;

    @Version
    @Column(nullable = false)
    private long version;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ComplianceSettingEntity() {
    }

    public void update(String nextValue, UserEntity updater) {
        settingValue = nextValue;
        updatedBy = updater;
    }

    public Long getId() { return id; }
    public String getSettingKey() { return settingKey; }
    public String getDisplayName() { return displayName; }
    public String getSettingValue() { return settingValue; }
    public String getValueType() { return valueType; }
    public String getDescription() { return description; }
    public UserEntity getUpdatedBy() { return updatedBy; }
    public long getVersion() { return version; }
    public Instant getUpdatedAt() { return updatedAt; }
}
