package cn.org.openbanking.dcc.infra.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "concept")
public class ConceptEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String definition;

    @Column(name = "domain_code")
    private String domainCode;

    @Column(nullable = false)
    private String owner;

    @Column(nullable = false)
    private String sensitivity;

    @Column(nullable = false)
    private String status;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected ConceptEntity() {
    }

    public ConceptEntity(UUID id, UUID tenantId, String code, String name, String definition, String domainCode,
                         String owner, String sensitivity, String status) {
        this.id = id;
        this.tenantId = tenantId;
        this.code = code;
        this.name = name;
        this.definition = definition;
        this.domainCode = domainCode;
        this.owner = owner;
        this.sensitivity = sensitivity;
        this.status = status;
        this.createdAt = OffsetDateTime.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getDefinition() {
        return definition;
    }

    public String getDomainCode() {
        return domainCode;
    }

    public String getOwner() {
        return owner;
    }

    public String getSensitivity() {
        return sensitivity;
    }

    public String getStatus() {
        return status;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setDefinition(String definition) {
        this.definition = definition;
    }

    public void setDomainCode(String domainCode) {
        this.domainCode = domainCode;
    }

    public void setOwner(String owner) {
        this.owner = owner;
    }

    public void setSensitivity(String sensitivity) {
        this.sensitivity = sensitivity;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
