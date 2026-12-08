package cn.org.openbanking.dcc.infra.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "reference")
public class ReferenceEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "from_kind", nullable = false)
    private String fromKind;

    @Column(name = "from_code", nullable = false)
    private String fromCode;

    @Column(name = "from_field", nullable = false)
    private String fromField;

    @Column(name = "to_kind", nullable = false)
    private String toKind;

    @Column(name = "to_code", nullable = false)
    private String toCode;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected ReferenceEntity() {
    }

    public ReferenceEntity(UUID id, UUID tenantId, String fromKind, String fromCode, String fromField,
                           String toKind, String toCode) {
        this.id = id;
        this.tenantId = tenantId;
        this.fromKind = fromKind;
        this.fromCode = fromCode;
        this.fromField = fromField;
        this.toKind = toKind;
        this.toCode = toCode;
        this.createdAt = OffsetDateTime.now();
    }

    public String getFromKind() {
        return fromKind;
    }

    public String getFromCode() {
        return fromCode;
    }

    public String getFromField() {
        return fromField;
    }
}
