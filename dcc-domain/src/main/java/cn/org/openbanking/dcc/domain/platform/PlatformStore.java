package cn.org.openbanking.dcc.domain.platform;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface PlatformStore {

    void createTenant(String code, String name, String planCode);

    List<TenantRow> tenants();

    java.util.Optional<TenantRow> tenant(String code);

    void assignPlan(String tenantCode, String planCode);

    Optional<Plan> plan(String code);

    void recordUsage(String tenantCode, String metric, int quantity, String period);

    Map<String, Integer> usage(String tenantCode, String period);

    int entityCount(String tenantCode);

    void saveInvoice(Invoice invoice);

    Optional<Invoice> findInvoice(String tenantCode, UUID id);

    /** Reads the invoice while holding its row lock for the surrounding transaction. */
    Optional<Invoice> findInvoiceForUpdate(String tenantCode, UUID id);

    void markPaid(UUID id);

    List<Invoice> invoices(String tenantCode);
}
