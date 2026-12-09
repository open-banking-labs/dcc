package cn.org.openbanking.dcc.domain.platform;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface PlatformStore {

    void createTenant(String code, String name, String planCode);

    List<TenantRow> tenants();

    java.util.Optional<TenantRow> tenant(String code);

    /** Resolves the code of a tenant by its persistence id; empty when the tenant does not exist. */
    Optional<String> tenantCode(UUID tenantId);

    /** Reads a tenant status by its persistence id; empty when the tenant does not exist. */
    Optional<String> tenantStatus(UUID tenantId);

    void assignPlan(String tenantCode, String planCode);

    Optional<Plan> plan(String code);

    void recordUsage(String tenantCode, String metric, int quantity, String period);

    Map<String, Integer> usage(String tenantCode, String period);

    int entityCount(String tenantCode);

    /** Returns the invoice as persisted; a PAID/PROCESSING invoice is never rewritten to ISSUED. */
    Invoice saveInvoice(Invoice invoice);

    Optional<Invoice> findInvoice(String tenantCode, UUID id);

    /** Reads the invoice while holding its row lock for the surrounding transaction. */
    Optional<Invoice> findInvoiceForUpdate(String tenantCode, UUID id);

    /** Conditional transition ISSUED -> PROCESSING; true only for the attempt that won the claim. */
    boolean claim(String tenantCode, UUID id);

    /** Conditional transition PROCESSING -> PAID. */
    boolean markPaid(UUID id);

    /** Conditional transition PROCESSING -> ISSUED, used to release a failed charge for retry. */
    boolean release(UUID id, String reason);

    List<Invoice> invoices(String tenantCode);
}
