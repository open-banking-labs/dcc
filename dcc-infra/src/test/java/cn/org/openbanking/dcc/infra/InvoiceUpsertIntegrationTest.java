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
    void secondInvoiceForSamePeriodUpdatesInvoiceAndReplacesLines() {
        String tenant = "invoice.upsert." + UUID.randomUUID().toString().substring(0, 8);
        String period = "2026-11";
        store.createTenant(tenant, "Invoice Upsert", "free");
        Invoice first = new Invoice(UUID.randomUUID(), tenant, period,
                List.of(InvoiceLine.of("subscription", 1, 1000)), 1000, "ISSUED");
        store.saveInvoice(first);

        Invoice second = new Invoice(UUID.randomUUID(), tenant, period,
                List.of(InvoiceLine.of("entities", 2, 500), InvoiceLine.of("calls", 3, 100)),
                1300, "PAID");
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
        assertThat(persisted.status()).isEqualTo("PAID");
        assertThat(persisted.lines()).extracting(InvoiceLine::metric)
                .containsExactlyInAnyOrder("entities", "calls");
        assertThat(store.invoices(tenant)).hasSize(1);
    }
}
