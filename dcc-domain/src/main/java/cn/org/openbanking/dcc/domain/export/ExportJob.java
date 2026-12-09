package cn.org.openbanking.dcc.domain.export;

import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Immutable job aggregate; status changes are only possible through its domain methods. */
public record ExportJob(UUID id, TenantId tenant, ExportType type, ExportFormat format, ExportScope scope,
                        String dialectCode, ExportStatus status, String fileName, String error, Instant createdAt,
                        boolean baseline) {

    /** Jobs created before ADR-0011 (and all non-DDL exports) use PostgreSQL. */
    public static final String DEFAULT_DIALECT = "POSTGRESQL";

    public ExportJob {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(tenant, "tenant");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(scope, "scope");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(createdAt, "createdAt");
        dialectCode = dialectCode == null || dialectCode.isBlank() ? DEFAULT_DIALECT : dialectCode;
    }

    public static ExportJob create(UUID id, TenantId tenant, ExportType type, ExportFormat format,
                                   ExportScope scope, Instant createdAt) {
        return create(id, tenant, type, format, scope, DEFAULT_DIALECT, createdAt);
    }

    public static ExportJob create(UUID id, TenantId tenant, ExportType type, ExportFormat format,
                                   ExportScope scope, String dialectCode, Instant createdAt) {
        return create(id, tenant, type, format, scope, dialectCode, false, createdAt);
    }

    public static ExportJob create(UUID id, TenantId tenant, ExportType type, ExportFormat format,
                                   ExportScope scope, String dialectCode, boolean baseline, Instant createdAt) {
        return new ExportJob(id, tenant, type, format, scope, dialectCode, ExportStatus.PENDING, null, null,
                createdAt, baseline);
    }

    /** Reconstitutes a stored job without replaying the status transitions. */
    public static ExportJob restore(UUID id, TenantId tenant, ExportType type, ExportFormat format,
                                    ExportScope scope, ExportStatus status, String fileName, String error,
                                    Instant createdAt) {
        return restore(id, tenant, type, format, scope, DEFAULT_DIALECT, status, fileName, error, createdAt);
    }

    public static ExportJob restore(UUID id, TenantId tenant, ExportType type, ExportFormat format,
                                    ExportScope scope, String dialectCode, ExportStatus status, String fileName,
                                    String error, Instant createdAt) {
        return restore(id, tenant, type, format, scope, dialectCode, false, status, fileName, error, createdAt);
    }

    public static ExportJob restore(UUID id, TenantId tenant, ExportType type, ExportFormat format,
                                    ExportScope scope, String dialectCode, boolean baseline, ExportStatus status,
                                    String fileName, String error, Instant createdAt) {
        return new ExportJob(id, tenant, type, format, scope, dialectCode, status, fileName, error, createdAt,
                baseline);
    }

    public ExportJob start() {
        requireStatus(ExportStatus.PENDING, "start");
        return copy(ExportStatus.RUNNING, null, null);
    }

    public ExportJob succeed(String fileName) {
        requireStatus(ExportStatus.RUNNING, "succeed");
        if (fileName == null || fileName.isBlank()) {
            throw new ValidationFailedException("fileName is required", "fileName");
        }
        return copy(ExportStatus.SUCCEEDED, fileName, null);
    }

    public ExportJob fail(String message) {
        requireStatus(ExportStatus.RUNNING, "fail");
        if (message == null || message.isBlank()) {
            message = "export failed";
        }
        return copy(ExportStatus.FAILED, null, message.length() > 1000 ? message.substring(0, 1000) : message);
    }

    private void requireStatus(ExportStatus expected, String action) {
        if (status != expected) {
            throw new ValidationFailedException("Cannot " + action + " a " + status + " export job", "status");
        }
    }

    private ExportJob copy(ExportStatus next, String nextFileName, String nextError) {
        return new ExportJob(id, tenant, type, format, scope, dialectCode, next, nextFileName, nextError, createdAt,
                baseline);
    }
}
