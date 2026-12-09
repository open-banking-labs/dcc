package cn.org.openbanking.dcc.app.platform;

import cn.org.openbanking.dcc.domain.platform.Invoice;
import cn.org.openbanking.dcc.domain.platform.InvoiceLine;
import cn.org.openbanking.dcc.domain.platform.Plan;
import cn.org.openbanking.dcc.domain.platform.PlatformStore;
import cn.org.openbanking.dcc.domain.platform.TenantRow;
import cn.org.openbanking.dcc.domain.shared.ConflictException;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Platform plane: tenants, plans, metering and invoices. */
public class PlatformUseCase {

    private static final Logger log = LoggerFactory.getLogger(PlatformUseCase.class);

    private final PlatformStore store;
    private final PaymentGateway paymentGateway;
    private final TransactionOperations transactions;

    /** Convenience constructor for callers without transactions; production wiring injects a template. */
    public PlatformUseCase(PlatformStore store, PaymentGateway paymentGateway) {
        this(store, paymentGateway, TransactionOperations.withoutTransaction());
    }

    public PlatformUseCase(PlatformStore store, PaymentGateway paymentGateway, TransactionOperations transactions) {
        this.store = store;
        this.paymentGateway = paymentGateway;
        this.transactions = transactions;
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
        Map<String, Integer> recorded = store.usage(tenantCode, normalize(period));
        Map<String, Integer> result = new java.util.LinkedHashMap<>();
        for (String metric : UsageRecorder.METRICS) {
            result.put(metric, recorded.getOrDefault(metric, 0));
        }
        recorded.forEach(result::putIfAbsent);
        return result;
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
        Invoice invoice = new Invoice(UUID.randomUUID(), tenantCode, normalized, lines, total, Invoice.ISSUED);
        return store.saveInvoice(invoice);
    }

    /**
     * Payment spans three phases: a short claim transaction, the external charge outside any
     * transaction, and a short settle transaction. The gateway receives the invoice id as its
     * idempotency key so a retry after an ambiguous DB failure cannot debit twice.
     */
    public Invoice payInvoice(String tenantCode, UUID invoiceId) {
        Invoice invoice = store.findInvoice(tenantCode, invoiceId)
                .orElseThrow(() -> new NotFoundException("Invoice not found: " + invoiceId));
        if (Invoice.PAID.equals(invoice.status())) {
            return invoice;
        }

        boolean claimed = Boolean.TRUE.equals(
                transactions.execute(status -> store.claim(tenantCode, invoiceId)));
        if (!claimed) {
            Invoice current = store.findInvoice(tenantCode, invoiceId)
                    .orElseThrow(() -> new NotFoundException("Invoice not found: " + invoiceId));
            if (Invoice.PAID.equals(current.status())) {
                return current;
            }
            throw new ConflictException("Invoice " + invoiceId + " is not payable (status "
                    + current.status() + ")");
        }

        PaymentGateway.PaymentReceipt receipt;
        try {
            receipt = paymentGateway.charge(tenantCode, invoice, invoiceId.toString());
        } catch (RuntimeException error) {
            release(invoiceId, "gateway error: " + error.getMessage());
            throw error;
        }
        if (!receipt.succeeded()) {
            release(invoiceId, receipt.message());
            throw new ValidationFailedException("Payment failed: " + receipt.message(), Map.of(
                    "providerRef", receipt.providerRef() == null ? "" : receipt.providerRef(),
                    "message", receipt.message() == null ? "" : receipt.message()));
        }

        boolean paid = Boolean.TRUE.equals(
                transactions.execute(status -> store.markPaid(invoiceId)));
        if (!paid) {
            Invoice current = store.findInvoice(tenantCode, invoiceId).orElse(invoice);
            if (Invoice.PAID.equals(current.status())) {
                return current;
            }
            throw new ConflictException("Invoice " + invoiceId + " could not be marked paid");
        }
        return new Invoice(invoice.id(), invoice.tenantCode(), invoice.period(), invoice.lines(),
                invoice.totalCents(), Invoice.PAID);
    }

    @Transactional(readOnly = true)
    public List<Invoice> invoices(String tenantCode) {
        return store.invoices(tenantCode);
    }

    /**
     * A failed charge returns the invoice to ISSUED so the caller can retry. If the release
     * itself fails the invoice stays PROCESSING on purpose: that blocks another charge until an
     * operator reconciles it, which is safer than debiting twice.
     */
    private void release(UUID invoiceId, String reason) {
        try {
            transactions.executeWithoutResult(status -> store.release(invoiceId, reason));
        } catch (RuntimeException releaseError) {
            log.warn("Could not release invoice {} after a failed charge: {}", invoiceId,
                    releaseError.getMessage());
        }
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
