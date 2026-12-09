package cn.org.openbanking.dcc.domain.platform;

import java.util.List;
import java.util.Map;
import java.util.Optional;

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

    List<Invoice> invoices(String tenantCode);
}
