package cn.org.openbanking.dcc.app;

import java.util.UUID;

/** Default identity generator; infrastructure may replace it with a tenant-aware implementation. */
public final class SystemIdGenerator implements IdGenerator {

    @Override
    public UUID next() {
        return UUID.randomUUID();
    }
}
