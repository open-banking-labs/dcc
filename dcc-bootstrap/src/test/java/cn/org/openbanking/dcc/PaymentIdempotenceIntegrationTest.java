package cn.org.openbanking.dcc;

import cn.org.openbanking.dcc.adapter.web.ApiExceptionHandler;
import cn.org.openbanking.dcc.app.platform.PaymentGateway;
import cn.org.openbanking.dcc.app.platform.PlatformUseCase;
import cn.org.openbanking.dcc.client.ErrorResponse;
import cn.org.openbanking.dcc.domain.platform.Invoice;
import cn.org.openbanking.dcc.domain.platform.InvoiceLine;
import cn.org.openbanking.dcc.domain.shared.ConflictException;
import cn.org.openbanking.dcc.infra.persistence.JdbcPlatformStore;
import cn.org.openbanking.dcc.infra.persistence.entity.LogicalEntityRow;
import jakarta.persistence.OptimisticLockException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

/** Claim/settle transactions keep payment idempotent; lock errors become CONFLICT/409. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
class PaymentIdempotenceIntegrationTest {
    @Autowired private PlatformUseCase platform;
    @MockitoSpyBean private JdbcPlatformStore store;
    @MockitoSpyBean private PaymentGateway gateway;
    @Autowired private PlatformTransactionManager transactions;

    private final AtomicInteger calls = new AtomicInteger();
    private final List<String> idempotencyKeys = new CopyOnWriteArrayList<>();
    private final CountDownLatch charging = new CountDownLatch(1);
    private final CountDownLatch secondAttempt = new CountDownLatch(1);

    @BeforeEach
    void recordCharges() {
        doAnswer(invocation -> {
            calls.incrementAndGet();
            idempotencyKeys.add(invocation.getArgument(2));
            return invocation.callRealMethod();
        }).when(gateway).charge(anyString(), any(Invoice.class), anyString());
    }

    @AfterEach
    void restoreCollaborators() {
        reset(gateway, store);
    }

    @Test
    void concurrentPaymentsCallGatewayOnlyOnce() throws Exception {
        doAnswer(invocation -> {
            calls.incrementAndGet();
            idempotencyKeys.add(invocation.getArgument(2));
            charging.countDown();
            await(secondAttempt);
            return invocation.callRealMethod();
        }).when(gateway).charge(anyString(), any(Invoice.class), anyString());

        String tenantCode = "race.pay" + UUID.randomUUID().toString().substring(0, 8);
        store.createTenant(tenantCode, "Race payer", "pro");
        Invoice invoice = new Invoice(UUID.randomUUID(), tenantCode, "2026-09",
                List.of(InvoiceLine.of("subscription", 1, 9900)), 9900, Invoice.ISSUED);
        store.saveInvoice(invoice);

        var transaction = new TransactionTemplate(transactions);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> transaction.execute(
                    status -> platform.payInvoice(invoice.tenantCode(), invoice.id())));
            var second = pool.submit(() -> {
                await(charging);
                secondAttempt.countDown();
                return transaction.execute(status -> platform.payInvoice(invoice.tenantCode(), invoice.id()));
            });

            Invoice firstResult = first.get(15, TimeUnit.SECONDS);
            assertThat(firstResult).isNotNull();
            assertThat(firstResult.status()).isEqualTo(Invoice.PAID);
            try {
                Invoice secondResult = second.get(15, TimeUnit.SECONDS);
                assertThat(secondResult).isNotNull();
                assertThat(secondResult.status()).isEqualTo(Invoice.PAID);
            } catch (ExecutionException error) {
                assertThat(error.getCause()).isInstanceOf(ConflictException.class);
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(calls.get()).isEqualTo(1);
        assertThat(idempotencyKeys).containsExactly(invoice.id().toString());
        assertThat(store.findInvoice(tenantCode, invoice.id()).orElseThrow().status())
                .isEqualTo(Invoice.PAID);
    }

    @Test
    void successfulChargeWithFailedPaidWriteIsNeverPaidAndNeverChargedTwice() {
        String tenantCode = "write.pay" + UUID.randomUUID().toString().substring(0, 8);
        store.createTenant(tenantCode, "Write failure payer", "pro");
        Invoice invoice = new Invoice(UUID.randomUUID(), tenantCode, "2026-08",
                List.of(InvoiceLine.of("subscription", 1, 9900)), 9900, Invoice.ISSUED);
        store.saveInvoice(invoice);

        doThrow(new IllegalStateException("invoice write failed"))
                .when(store).markPaid(any(UUID.class));

        assertThatThrownBy(() -> platform.payInvoice(invoice.tenantCode(), invoice.id()))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("invoice write failed");
        assertThat(store.findInvoice(tenantCode, invoice.id()).orElseThrow().status())
                .isEqualTo(Invoice.PROCESSING);
        assertThat(calls.get()).isEqualTo(1);
        assertThat(idempotencyKeys).containsExactly(invoice.id().toString());

        assertThatThrownBy(() -> platform.payInvoice(invoice.tenantCode(), invoice.id()))
                .isInstanceOf(ConflictException.class);
        assertThat(calls.get()).isEqualTo(1);
        assertThat(idempotencyKeys).containsExactly(invoice.id().toString());
        assertThat(store.findInvoice(tenantCode, invoice.id()).orElseThrow().status())
                .isEqualTo(Invoice.PROCESSING);
    }

    @Test
    void lockFailuresMapToConflict() {
        var handler = new ApiExceptionHandler();
        assertConflict(handler.optimisticLock(new OptimisticLockException("stale row")));
        assertConflict(handler.optimisticLock(
                new ObjectOptimisticLockingFailureException(LogicalEntityRow.class, UUID.randomUUID())));
    }

    private static void assertConflict(ResponseEntity<ErrorResponse> response) {
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("CONFLICT");
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(15, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting for the second payment attempt");
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted waiting for the second payment attempt", error);
        }
    }
}
