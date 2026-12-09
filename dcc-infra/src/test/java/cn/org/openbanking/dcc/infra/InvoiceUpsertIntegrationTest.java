package cn.org.openbanking.dcc.infra;

import cn.org.openbanking.dcc.domain.platform.Invoice;
import cn.org.openbanking.dcc.domain.platform.InvoiceLine;
import cn.org.openbanking.dcc.infra.persistence.JdbcPlatformStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Invoice upsert against the real Flyway schema: portable SQL instead of H2 MERGE. */
@SpringBootTest
class InvoiceUpsertIntegrationTest {

    @Autowired
    private JdbcPlatformStore store;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void secondIssuedInvoiceForSamePeriodUpdatesInvoiceAndReplacesLines() {
        String tenant = "invoice.upsert." + UUID.randomUUID().toString().substring(0, 8);
        String period = "2026-11";
        store.createTenant(tenant, "Invoice Upsert", "free");
        Invoice first = new Invoice(UUID.randomUUID(), tenant, period,
                List.of(InvoiceLine.of("subscription", 1, 1000)), 1000, Invoice.ISSUED);
        store.saveInvoice(first);

        Invoice second = new Invoice(UUID.randomUUID(), tenant, period,
                List.of(InvoiceLine.of("entities", 2, 500), InvoiceLine.of("calls", 3, 100)),
                1300, Invoice.ISSUED);
        store.saveInvoice(second);

        UUID tenantId = jdbc.queryForObject("select id from tenant where code = ?", UUID.class, tenant);
        assertThat(jdbc.queryForObject("select count(*) from invoice where tenant_id = ? and period = ?",
                Integer.class, tenantId, period)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from invoice_line where invoice_id = ?",
                Integer.class, first.id())).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from invoice_line where invoice_id = ?",
                Integer.class, second.id())).isZero();

        Invoice persisted = store.findInvoice(tenant, first.id()).orElseThrow();
        assertThat(persisted.totalCents()).isEqualTo(1300);
        assertThat(persisted.status()).isEqualTo(Invoice.ISSUED);
        assertThat(persisted.lines()).extracting(InvoiceLine::metric)
                .containsExactlyInAnyOrder("entities", "calls");
        assertThat(store.invoices(tenant)).hasSize(1);
    }

    @Test
    void paidInvoiceIsNotRevertedToIssuedByInvoiceRerun() {
        String tenant = "invoice.paid." + UUID.randomUUID().toString().substring(0, 8);
        String period = "2026-10";
        store.createTenant(tenant, "Paid Rerun", "free");
        Invoice issued = new Invoice(UUID.randomUUID(), tenant, period,
                List.of(InvoiceLine.of("subscription", 1, 9900)), 9900, Invoice.ISSUED);
        store.saveInvoice(issued);
        assertThat(store.claim(tenant, issued.id())).isTrue();
        assertThat(store.markPaid(issued.id())).isTrue();

        Invoice rerun = new Invoice(UUID.randomUUID(), tenant, period,
                List.of(InvoiceLine.of("subscription", 1, 1)), 1, Invoice.ISSUED);
        Invoice saved = store.saveInvoice(rerun);

        assertThat(saved.id()).isEqualTo(issued.id());
        assertThat(saved.status()).isEqualTo(Invoice.PAID);
        assertThat(saved.totalCents()).isEqualTo(9900);
        Invoice persisted = store.findInvoice(tenant, issued.id()).orElseThrow();
        assertThat(persisted.status()).isEqualTo(Invoice.PAID);
        assertThat(persisted.totalCents()).isEqualTo(9900);
        assertThat(persisted.lines()).extracting(InvoiceLine::amountCents).containsExactly(9900L);
    }

    @Test
    void conditionalStatusUpdatesOnlyMoveBetweenLegalStates() {
        String tenant = "invoice.state." + UUID.randomUUID().toString().substring(0, 8);
        store.createTenant(tenant, "Invoice State", "free");
        Invoice invoice = new Invoice(UUID.randomUUID(), tenant, "2026-09",
                List.of(InvoiceLine.of("subscription", 1, 100)), 100, Invoice.ISSUED);
        store.saveInvoice(invoice);

        assertThat(store.markPaid(invoice.id())).isFalse();
        assertThat(store.release(invoice.id(), "not processing")).isFalse();
        assertThat(store.claim(tenant, invoice.id())).isTrue();
        assertThat(store.claim(tenant, invoice.id())).isFalse();
        assertThat(store.findInvoice(tenant, invoice.id()).orElseThrow().status())
                .isEqualTo(Invoice.PROCESSING);
        assertThat(store.release(invoice.id(), "gateway declined")).isTrue();
        assertThat(store.findInvoice(tenant, invoice.id()).orElseThrow().status()).isEqualTo(Invoice.ISSUED);
        assertThat(store.claim(tenant, invoice.id())).isTrue();
        assertThat(store.markPaid(invoice.id())).isTrue();
        assertThat(store.release(invoice.id(), "too late")).isFalse();
        assertThat(store.findInvoice(tenant, invoice.id()).orElseThrow().status()).isEqualTo(Invoice.PAID);
    }
}
