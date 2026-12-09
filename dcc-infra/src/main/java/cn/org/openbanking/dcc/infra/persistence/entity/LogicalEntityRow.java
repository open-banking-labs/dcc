package cn.org.openbanking.dcc.infra.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Identity row (L2); the version body lives in {@link LogicalEntityVersionEntity}. */
@Entity
@Table(name = "logical_entity")
public class LogicalEntityRow {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String code;

    @Column(name = "concept_code", nullable = false)
    private String conceptCode;

    @Column(nullable = false)
    private String name;

    private String description;

    @Column(name = "extends_code")
    private String extendsCode;

    @Column(nullable = false)
    private String status;

    @Column(name = "current_version", nullable = false)
    private String currentVersion;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Version
    @Column(name = "row_version", nullable = false)
    private long rowVersion;

    protected LogicalEntityRow() {
    }

    public LogicalEntityRow(UUID id, UUID tenantId, String code, String conceptCode, String name, String description,
                            String extendsCode, String status, String currentVersion) {
        this.id = id;
        this.tenantId = tenantId;
        this.code = code;
        this.conceptCode = conceptCode;
        this.name = name;
        this.description = description;
        this.extendsCode = extendsCode;
        this.status = status;
        this.currentVersion = currentVersion;
        this.createdAt = OffsetDateTime.now();
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getConceptCode() {
        return conceptCode;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getExtendsCode() {
        return extendsCode;
    }

    public String getStatus() {
        return status;
    }

    public String getCurrentVersion() {
        return currentVersion;
    }

    public void setConceptCode(String conceptCode) {
        this.conceptCode = conceptCode;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setExtendsCode(String extendsCode) {
        this.extendsCode = extendsCode;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public void setCurrentVersion(String currentVersion) {
        this.currentVersion = currentVersion;
    }
}
