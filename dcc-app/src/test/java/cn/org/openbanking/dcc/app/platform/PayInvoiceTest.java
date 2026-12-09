package cn.org.openbanking.dcc.app.platform;

import cn.org.openbanking.dcc.domain.platform.Invoice;
import cn.org.openbanking.dcc.domain.platform.InvoiceLine;
import cn.org.openbanking.dcc.domain.platform.Plan;
import cn.org.openbanking.dcc.domain.platform.PlatformStore;
import cn.org.openbanking.dcc.domain.platform.TenantRow;
import cn.org.openbanking.dcc.domain.shared.ConflictException;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 支付用例与 fake 网关规则：状态机、幂等键、失败回退与并发冲突。 */
class PayInvoiceTest {

    private static final String TENANT = "acme.pay";

    @Test
    void payInvoiceMarksIssuedInvoicePaid() {
        InMemoryPlatformStore store = new InMemoryPlatformStore();
        Invoice issued = store.save(invoice(9900, Invoice.ISSUED));
        RecordingGateway gateway = new RecordingGateway(new FakePaymentGateway());

        Invoice paid = new PlatformUseCase(store, gateway).payInvoice(TENANT, issued.id());

        assertThat(paid.status()).isEqualTo(Invoice.PAID);
        assertThat(store.findInvoice(TENANT, issued.id()).orElseThrow().status()).isEqualTo(Invoice.PAID);
        assertThat(gateway.calls).isEqualTo(1);
        assertThat(gateway.tenantCode).isEqualTo(TENANT);
        assertThat(gateway.idempotencyKey).isEqualTo(issued.id().toString());
        assertThat(gateway.receipt.succeeded()).isTrue();
        assertThat(gateway.receipt.providerRef()).startsWith("fake-");
        assertThat(store.claimCalls).isEqualTo(1);
        assertThat(store.markPaidCalls).isEqualTo(1);
        assertThat(store.releaseCalls).isZero();
    }

    @Test
    void repeatedPaymentDoesNotChargeAgain() {
        InMemoryPlatformStore store = new InMemoryPlatformStore();
        Invoice issued = store.save(invoice(9900, Invoice.ISSUED));
        RecordingGateway gateway = new RecordingGateway(new FakePaymentGateway());
        PlatformUseCase useCase = new PlatformUseCase(store, gateway);

        assertThat(useCase.payInvoice(TENANT, issued.id()).status()).isEqualTo(Invoice.PAID);
        assertThat(useCase.payInvoice(TENANT, issued.id()).status()).isEqualTo(Invoice.PAID);
        assertThat(gateway.calls).isEqualTo(1);
        assertThat(store.markPaidCalls).isEqualTo(1);
    }

    @Test
    void gatewayFailureReturnsInvoiceToIssuedAndRetrySucceeds() {
        InMemoryPlatformStore store = new InMemoryPlatformStore();
        Invoice issued = store.save(invoice(9900, Invoice.ISSUED));
        RecordingGateway gateway = new RecordingGateway(new FakePaymentGateway());
        gateway.failuresRemaining = 1;
        PlatformUseCase useCase = new PlatformUseCase(store, gateway);

        assertThatThrownBy(() -> useCase.payInvoice(TENANT, issued.id()))
                .isInstanceOf(ValidationFailedException.class);
        assertThat(store.findInvoice(TENANT, issued.id()).orElseThrow().status()).isEqualTo(Invoice.ISSUED);
        assertThat(store.releaseCalls).isEqualTo(1);
        assertThat(store.markPaidCalls).isZero();

        Invoice paid = useCase.payInvoice(TENANT, issued.id());

        assertThat(paid.status()).isEqualTo(Invoice.PAID);
        assertThat(store.findInvoice(TENANT, issued.id()).orElseThrow().status()).isEqualTo(Invoice.PAID);
        assertThat(gateway.calls).isEqualTo(2);
    }

    @Test
    void successfulChargeWithFailedPaidWriteNeverReportsPaidOrChargesTwice() {
        InMemoryPlatformStore store = new InMemoryPlatformStore();
        Invoice issued = store.save(invoice(9900, Invoice.ISSUED));
        RecordingGateway gateway = new RecordingGateway(new FakePaymentGateway());
        store.failMarkPaid = true;
        PlatformUseCase useCase = new PlatformUseCase(store, gateway);

        assertThatThrownBy(() -> useCase.payInvoice(TENANT, issued.id()))
                .isInstanceOf(IllegalStateException.class);
        assertThat(store.findInvoice(TENANT, issued.id()).orElseThrow().status())
                .isEqualTo(Invoice.PROCESSING);
        assertThat(gateway.calls).isEqualTo(1);
        assertThat(gateway.idempotencyKey).isEqualTo(issued.id().toString());

        assertThatThrownBy(() -> useCase.payInvoice(TENANT, issued.id()))
                .isInstanceOf(ConflictException.class)
                .extracting(error -> ((DomainException) error).errorCode())
                .isEqualTo(ErrorCode.CONFLICT);
        assertThat(gateway.calls).isEqualTo(1);
        assertThat(gateway.idempotencyKeys).containsExactly(issued.id().toString());
        assertThat(store.findInvoice(TENANT, issued.id()).orElseThrow().status())
                .isEqualTo(Invoice.PROCESSING);
    }

    @Test
    void invoiceAlreadyInFlightConflictsWithoutCharging() {
        InMemoryPlatformStore store = new InMemoryPlatformStore();
        Invoice processing = store.save(invoice(9900, Invoice.PROCESSING));
        RecordingGateway gateway = new RecordingGateway(new FakePaymentGateway());

        assertThatThrownBy(() -> new PlatformUseCase(store, gateway).payInvoice(TENANT, processing.id()))
                .isInstanceOf(ConflictException.class)
                .extracting(error -> ((DomainException) error).errorCode())
                .isEqualTo(ErrorCode.CONFLICT);
        assertThat(gateway.calls).isZero();
        assertThat(store.findInvoice(TENANT, processing.id()).orElseThrow().status())
                .isEqualTo(Invoice.PROCESSING);
    }

    @Test
    void paymentOfUnknownInvoiceIsNotFound() {
        RecordingGateway gateway = new RecordingGateway(new FakePaymentGateway());
        PlatformUseCase useCase = new PlatformUseCase(new InMemoryPlatformStore(), gateway);
        UUID missing = UUID.randomUUID();

        assertThatThrownBy(() -> useCase.payInvoice(TENANT, missing))
                .isInstanceOf(NotFoundException.class)
                .extracting(error -> ((DomainException) error).errorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
        assertThat(gateway.calls).isZero();
    }

    @Test
    void zeroAmountInvoiceIsRejectedByFakeGateway() {
        InMemoryPlatformStore store = new InMemoryPlatformStore();
        Invoice zero = store.save(invoice(0, Invoice.ISSUED));
        RecordingGateway gateway = new RecordingGateway(new FakePaymentGateway());
        PlatformUseCase useCase = new PlatformUseCase(store, gateway);

        assertThatThrownBy(() -> useCase.payInvoice(TENANT, zero.id()))
                .isInstanceOf(ValidationFailedException.class)
                .satisfies(error -> {
                    assertThat(((DomainException) error).errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(((DomainException) error).details()).containsKeys("providerRef", "message");
                    assertThat(((DomainException) error).details().get("message")).asString().isNotBlank();
                });
        assertThat(store.findInvoice(TENANT, zero.id()).orElseThrow().status()).isEqualTo(Invoice.ISSUED);
        assertThat(store.markPaidCalls).isZero();
        assertThat(store.releaseCalls).isEqualTo(1);
        assertThat(gateway.receipt.succeeded()).isFalse();
    }

    private static Invoice invoice(long totalCents, String status) {
        return new Invoice(UUID.randomUUID(), TENANT, "2026-12",
                List.of(InvoiceLine.of("subscription", 1, totalCents)), totalCents, status);
    }

    private static final class RecordingGateway implements PaymentGateway {

        private final PaymentGateway delegate;
        private final List<String> idempotencyKeys = new ArrayList<>();
        private int calls;
        private int failuresRemaining;
        private String tenantCode;
        private String idempotencyKey;
        private PaymentReceipt receipt;

        private RecordingGateway(PaymentGateway delegate) {
            this.delegate = delegate;
        }

        @Override
        public PaymentReceipt charge(String tenantCode, Invoice invoice) {
            return charge(tenantCode, invoice, invoice.id().toString());
        }

        @Override
        public PaymentReceipt charge(String tenantCode, Invoice invoice, String idempotencyKey) {
            this.calls++;
            this.tenantCode = tenantCode;
            this.idempotencyKey = idempotencyKey;
            this.idempotencyKeys.add(idempotencyKey);
            if (failuresRemaining > 0) {
                failuresRemaining--;
                this.receipt = new PaymentReceipt("fake-declined", false, "Gateway declined the charge");
                return receipt;
            }
            this.receipt = delegate.charge(tenantCode, invoice, idempotencyKey);
            return receipt;
        }
    }

    private static final class InMemoryPlatformStore implements PlatformStore {

        private final Map<UUID, Invoice> invoices = new LinkedHashMap<>();
        private final List<String> releaseReasons = new ArrayList<>();
        private int claimCalls;
        private int markPaidCalls;
        private int releaseCalls;
        private boolean failMarkPaid;

        private Invoice save(Invoice invoice) {
            invoices.put(invoice.id(), invoice);
            return invoice;
        }

        @Override
        public Optional<Invoice> findInvoice(String tenantCode, UUID id) {
            return Optional.ofNullable(invoices.get(id))
                    .filter(invoice -> invoice.tenantCode().equals(tenantCode));
        }

        @Override
        public Optional<Invoice> findInvoiceForUpdate(String tenantCode, UUID id) {
            return findInvoice(tenantCode, id);
        }

        @Override
        public boolean claim(String tenantCode, UUID id) {
            claimCalls++;
            Invoice current = invoices.get(id);
            if (current == null || !current.tenantCode().equals(tenantCode) || !Invoice.ISSUED.equals(current.status())) {
                return false;
            }
            save(copy(current, Invoice.PROCESSING));
            return true;
        }

        @Override
        public boolean markPaid(UUID id) {
            markPaidCalls++;
            if (failMarkPaid) {
                throw new IllegalStateException("invoice write failed");
            }
            Invoice current = invoices.get(id);
            if (current == null || !Invoice.PROCESSING.equals(current.status())) {
                return false;
            }
            save(copy(current, Invoice.PAID));
            return true;
        }

        @Override
        public boolean release(UUID id, String reason) {
            releaseCalls++;
            releaseReasons.add(reason);
            Invoice current = invoices.get(id);
            if (current == null || !Invoice.PROCESSING.equals(current.status())) {
                return false;
            }
            save(copy(current, Invoice.ISSUED));
            return true;
        }

        @Override
        public Invoice saveInvoice(Invoice invoice) {
            Invoice existing = invoices.values().stream()
                    .filter(candidate -> candidate.tenantCode().equals(invoice.tenantCode())
                            && candidate.period().equals(invoice.period()))
                    .findFirst().orElse(null);
            if (existing != null && existing.settledOrInFlight()) {
                return existing;
            }
            return save(invoice);
        }

        @Override
        public void createTenant(String code, String name, String planCode) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<TenantRow> tenants() {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<TenantRow> tenant(String code) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<String> tenantCode(UUID tenantId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<String> tenantStatus(UUID tenantId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void assignPlan(String tenantCode, String planCode) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<Plan> plan(String code) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void recordUsage(String tenantCode, String metric, int quantity, String period) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Map<String, Integer> usage(String tenantCode, String period) {
            throw new UnsupportedOperationException();
        }

        @Override
        public int entityCount(String tenantCode) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Invoice> invoices(String tenantCode) {
            return invoices.values().stream()
                    .filter(invoice -> invoice.tenantCode().equals(tenantCode))
                    .toList();
        }

        private static Invoice copy(Invoice invoice, String status) {
            return new Invoice(invoice.id(), invoice.tenantCode(), invoice.period(), invoice.lines(),
                    invoice.totalCents(), status);
        }
    }
}
