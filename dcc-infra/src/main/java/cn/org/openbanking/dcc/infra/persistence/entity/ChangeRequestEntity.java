package cn.org.openbanking.dcc.infra.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "change_request")
public class ChangeRequestEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "target_type", nullable = false)
    private String targetType;

    @Column(name = "target_code", nullable = false)
    private String targetCode;

    @Column(name = "change_kind", nullable = false)
    private String changeKind;

    @Lob
    @Column(nullable = false)
    private String diff;

    @Column(nullable = false)
    private String status;

    @Column(name = "requested_by")
    private String requestedBy;

    @Column(name = "decided_by")
    private String decidedBy;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    public ChangeRequestEntity(UUID id, UUID tenantId, String targetType, String targetCode, String changeKind,
                               String diff, String status, String requestedBy, OffsetDateTime createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.targetType = targetType;
        this.targetCode = targetCode;
        this.changeKind = changeKind;
        this.diff = diff;
        this.status = status;
        this.requestedBy = requestedBy;
        this.createdAt = createdAt;
    }

    protected ChangeRequestEntity() {
    }
}
