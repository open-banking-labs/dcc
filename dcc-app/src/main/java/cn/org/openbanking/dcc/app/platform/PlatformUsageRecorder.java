package cn.org.openbanking.dcc.app.platform;

import cn.org.openbanking.dcc.domain.platform.PlatformStore;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;

import java.time.YearMonth;

/**
 * Adds one unit to the current tenant's monthly metering bucket. Recording runs in the caller's
 * transaction so a failed or rolled-back write never leaves a metering row behind.
 */
public final class PlatformUsageRecorder implements UsageRecorder {

    private final TenantProvider tenants;
    private final PlatformStore store;

    public PlatformUsageRecorder(TenantProvider tenants, PlatformStore store) {
        this.tenants = tenants;
        this.store = store;
    }

    @Override
    public void record(String metric) {
        TenantId tenant = tenants.current();
        String tenantCode = store.tenantCode(tenant.value())
                .orElseThrow(() -> new NotFoundException("Tenant not found: " + tenant.value()));
        store.recordUsage(tenantCode, metric, 1, YearMonth.now().toString());
    }
}
