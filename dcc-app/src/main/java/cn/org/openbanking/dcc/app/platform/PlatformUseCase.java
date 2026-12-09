package cn.org.openbanking.dcc.app.platform;

import cn.org.openbanking.dcc.domain.platform.Invoice;
import cn.org.openbanking.dcc.domain.platform.InvoiceLine;
import cn.org.openbanking.dcc.domain.platform.Plan;
import cn.org.openbanking.dcc.domain.platform.PlatformStore;
import cn.org.openbanking.dcc.domain.platform.TenantRow;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Platform plane: tenants, plans, metering and invoices. */
public class PlatformUseCase {

    private final PlatformStore store;
    private final PaymentGateway paymentGateway;

    public PlatformUseCase(PlatformStore store, PaymentGateway paymentGateway) {
        this.store = store;
        this.paymentGateway = paymentGateway;
    }

    @Transactional
    public TenantRow createTenant(String code, String name, String planCode) {
        require(code, "code");
        require(name, "name");
        String plan = planCode == null || planCode.isBlank() ? "free" : planCode;
        store.plan(plan).orElseThrow(() -> new ValidationFailedException("Unknown plan: " + plan, "planCode"));
        store.createTenant(code.trim(), name.trim(), plan);
        return store.tenant(code.trim()).orElseThrow();
    }

    @Transactional(readOnly = true)
    public List<TenantRow> tenants() {
        return store.tenants();
    }

    @Transactional
    public TenantRow assignPlan(String tenantCode, String planCode) {
        store.plan(planCode).orElseThrow(() -> new ValidationFailedException("Unknown plan: " + planCode, "planCode"));
        store.assignPlan(tenantCode, planCode);
        return store.tenant(tenantCode).orElseThrow(() -> new NotFoundException("Tenant not found: " + tenantCode));
    }

    @Transactional
    public void recordUsage(String tenantCode, String metric, int quantity) {
        store.recordUsage(tenantCode, metric, quantity, YearMonth.now().toString());
    }

    @Transactional(readOnly = true)
    public Map<String, Integer> usage(String tenantCode, String period) {
        return store.usage(tenantCode, normalize(period));
    }

    @Transactional
    public Invoice generateInvoice(String tenantCode, String period) {
        TenantRow tenant = store.tenant(tenantCode)
                .orElseThrow(() -> new NotFoundException("Tenant not found: " + tenantCode));
        String normalized = normalize(period);
        Plan plan = store.plan(tenant.planCode() == null ? "free" : tenant.planCode())
                .orElseThrow(() -> new ValidationFailedException("Unknown plan", "planCode"));
        int entities = store.entityCount(tenantCode);
        int calls = store.usage(tenantCode, normalized).values().stream().mapToInt(Integer::intValue).sum();
        List<InvoiceLine> lines = List.of(
                InvoiceLine.of("subscription", 1, plan.monthlyPriceCents()),
                InvoiceLine.of("entities", entities, 10),
                InvoiceLine.of("calls", calls, 1));
        long total = lines.stream().mapToLong(InvoiceLine::amountCents).sum();
        Invoice invoice = new Invoice(UUID.randomUUID(), tenantCode, normalized, lines, total, "ISSUED");
        store.saveInvoice(invoice);
        return invoice;
    }

    @Transactional
    public Invoice payInvoice(String tenantCode, UUID invoiceId) {
        Invoice invoice = store.findInvoiceForUpdate(tenantCode, invoiceId)
                .orElseThrow(() -> new NotFoundException("Invoice not found: " + invoiceId));
        if ("PAID".equals(invoice.status())) {
            return invoice;
        }
        PaymentGateway.PaymentReceipt receipt = paymentGateway.charge(tenantCode, invoice);
        if (!receipt.succeeded()) {
            throw new ValidationFailedException("Payment failed: " + receipt.message(), Map.of(
                    "providerRef", receipt.providerRef() == null ? "" : receipt.providerRef(),
                    "message", receipt.message() == null ? "" : receipt.message()));
        }
        store.markPaid(invoiceId);
        return new Invoice(invoice.id(), invoice.tenantCode(), invoice.period(), invoice.lines(),
                invoice.totalCents(), "PAID");
    }

    @Transactional(readOnly = true)
    public List<Invoice> invoices(String tenantCode) {
        return store.invoices(tenantCode);
    }

    private static String normalize(String period) {
        return period == null || period.isBlank() ? YearMonth.now().toString() : period;
    }

    private static void require(String value, String path) {
        if (value == null || value.isBlank()) {
            throw new ValidationFailedException(path + " is required", path);
        }
    }
}
