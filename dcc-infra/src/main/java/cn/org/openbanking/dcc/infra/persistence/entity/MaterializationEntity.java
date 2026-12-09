package cn.org.openbanking.dcc.infra.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "materialization")
public class MaterializationEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "entity_code", nullable = false)
    private String entityCode;

    @Column(name = "entity_version", nullable = false)
    private String entityVersion;

    @Column(name = "application_code", nullable = false)
    private String applicationCode;

    @Column(name = "target_kind", nullable = false)
    private String targetKind;

    @Column(name = "target_name", nullable = false)
    private String targetName;

    @Column(nullable = false)
    private String content;

    @Column(name = "content_hash", nullable = false)
    private String contentHash;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    /** Optimistic lock: the mapping use case reads a projection and later writes it back. */
    @Version
    @Column(name = "row_version", nullable = false)
    private long rowVersion;

    protected MaterializationEntity() {
    }

    public MaterializationEntity(UUID id, UUID tenantId, String entityCode, String entityVersion,
                                 String applicationCode, String targetKind, String targetName, String content,
                                 String contentHash) {
        this.id = id;
        this.tenantId = tenantId;
        this.entityCode = entityCode;
        this.entityVersion = entityVersion;
        this.applicationCode = applicationCode;
        this.targetKind = targetKind;
        this.targetName = targetName;
        this.content = content;
        this.contentHash = contentHash;
        this.createdAt = OffsetDateTime.now();
    }

    public void setEntityCode(String entityCode) {
        this.entityCode = entityCode;
    }

    public void setEntityVersion(String entityVersion) {
        this.entityVersion = entityVersion;
    }

    public void setApplicationCode(String applicationCode) {
        this.applicationCode = applicationCode;
    }

    public void setTargetKind(String targetKind) {
        this.targetKind = targetKind;
    }

    public void setTargetName(String targetName) {
        this.targetName = targetName;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getContent() {
        return content;
    }

    public void setContentHash(String contentHash) {
        this.contentHash = contentHash;
    }

    public long getRowVersion() {
        return rowVersion;
    }
}
