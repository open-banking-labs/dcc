package cn.org.openbanking.dcc.domain.shared;

import java.util.Objects;
import java.util.UUID;

/** Tenant identity. Every persisted row is scoped by it. */
public record TenantId(UUID value) {

    public TenantId {
        Objects.requireNonNull(value, "value");
    }

    public static TenantId of(String value) {
        return new TenantId(UUID.fromString(value));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
