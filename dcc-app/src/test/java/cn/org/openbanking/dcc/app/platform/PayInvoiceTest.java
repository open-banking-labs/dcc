package cn.org.openbanking.dcc.app.platform;

import cn.org.openbanking.dcc.domain.platform.Invoice;
import cn.org.openbanking.dcc.domain.platform.InvoiceLine;
import cn.org.openbanking.dcc.domain.platform.Plan;
import cn.org.openbanking.dcc.domain.platform.PlatformStore;
import cn.org.openbanking.dcc.domain.platform.TenantRow;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 支付用例与 fake 网关规则：成功、幂等、未找到、金额为 0。 */
class PayInvoiceTest {

    private static final String TENANT = "acme.pay";

    @Test
    void payInvoiceMarksIssuedInvoicePaid() {
        InMemoryPlatformStore store = new InMemoryPlatformStore();
        Invoice issued = store.save(invoice(9900, "ISSUED"));
        RecordingGateway gateway = new RecordingGateway(new FakePaymentGateway());

        Invoice paid = new PlatformUseCase(store, gateway).payInvoice(TENANT, issued.id());

        assertThat(paid.status()).isEqualTo("PAID");
        assertThat(store.findInvoice(TENANT, issued.id()).orElseThrow().status()).isEqualTo("PAID");
        assertThat(gateway.calls).isEqualTo(1);
        assertThat(gateway.tenantCode).isEqualTo(TENANT);
        assertThat(gateway.receipt.succeeded()).isTrue();
        assertThat(gateway.receipt.providerRef()).startsWith("fake-");
    }

    @Test
    void repeatedPaymentDoesNotChargeAgain() {
        InMemoryPlatformStore store = new InMemoryPlatformStore();
        Invoice issued = store.save(invoice(9900, "ISSUED"));
        RecordingGateway gateway = new RecordingGateway(new FakePaymentGateway());
        PlatformUseCase useCase = new PlatformUseCase(store, gateway);

        assertThat(useCase.payInvoice(TENANT, issued.id()).status()).isEqualTo("PAID");
        assertThat(useCase.payInvoice(TENANT, issued.id()).status()).isEqualTo("PAID");
        assertThat(gateway.calls).isEqualTo(1);
        assertThat(store.markPaidCalls).isEqualTo(1);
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
        Invoice zero = store.save(invoice(0, "ISSUED"));
        RecordingGateway gateway = new RecordingGateway(new FakePaymentGateway());
        PlatformUseCase useCase = new PlatformUseCase(store, gateway);

        assertThatThrownBy(() -> useCase.payInvoice(TENANT, zero.id()))
                .isInstanceOf(ValidationFailedException.class)
                .satisfies(error -> {
                    assertThat(((DomainException) error).errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(((DomainException) error).details()).containsKeys("providerRef", "message");
                    assertThat(((DomainException) error).details().get("message")).asString().isNotBlank();
                });
        assertThat(store.findInvoice(TENANT, zero.id()).orElseThrow().status()).isEqualTo("ISSUED");
        assertThat(store.markPaidCalls).isZero();
        assertThat(gateway.receipt.succeeded()).isFalse();
    }

    private static Invoice invoice(long totalCents, String status) {
        return new Invoice(UUID.randomUUID(), TENANT, "2026-12",
                List.of(InvoiceLine.of("subscription", 1, totalCents)), totalCents, status);
    }

    private static final class RecordingGateway implements PaymentGateway {

        private final PaymentGateway delegate;
        private int calls;
        private String tenantCode;
        private PaymentReceipt receipt;

        private RecordingGateway(PaymentGateway delegate) {
            this.delegate = delegate;
        }

        @Override
        public PaymentReceipt charge(String tenantCode, Invoice invoice) {
            this.calls++;
            this.tenantCode = tenantCode;
            this.receipt = delegate.charge(tenantCode, invoice);
            return receipt;
        }
    }

    private static final class InMemoryPlatformStore implements PlatformStore {

        private final Map<UUID, Invoice> invoices = new LinkedHashMap<>();
        private int markPaidCalls;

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
        public void markPaid(UUID id) {
            markPaidCalls++;
            Invoice current = invoices.get(id);
            if (current != null) {
                save(new Invoice(current.id(), current.tenantCode(), current.period(), current.lines(),
                        current.totalCents(), "PAID"));
            }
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
        public void saveInvoice(Invoice invoice) {
            save(invoice);
        }

        @Override
        public List<Invoice> invoices(String tenantCode) {
            throw new UnsupportedOperationException();
        }
    }
}
