package cn.org.openbanking.dcc.infra.persistence;

import cn.org.openbanking.dcc.domain.platform.Invoice;
import cn.org.openbanking.dcc.domain.platform.InvoiceLine;
import cn.org.openbanking.dcc.domain.platform.Plan;
import cn.org.openbanking.dcc.domain.platform.PlatformStore;
import cn.org.openbanking.dcc.domain.platform.TenantRow;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcPlatformStore implements PlatformStore {

    private final JdbcTemplate jdbc;

    public JdbcPlatformStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void createTenant(String code, String name, String planCode) {
        jdbc.update("insert into tenant (id, code, name, status, plan_code) values (?, ?, ?, 'ACTIVE', ?)",
                UUID.randomUUID(), code, name, planCode);
    }

    @Override
    public List<TenantRow> tenants() {
        return jdbc.query("select code, name, status, plan_code from tenant order by code",
                (rs, rowNum) -> new TenantRow(rs.getString("code"), rs.getString("name"),
                        rs.getString("status"), rs.getString("plan_code")));
    }

    @Override
    public Optional<TenantRow> tenant(String code) {
        return jdbc.query("select code, name, status, plan_code from tenant where code = ?",
                (rs, rowNum) -> new TenantRow(rs.getString("code"), rs.getString("name"),
                        rs.getString("status"), rs.getString("plan_code")), code).stream().findFirst();
    }

    @Override
    public Optional<String> tenantCode(UUID tenantId) {
        return jdbc.query("select code from tenant where id = ?",
                (rs, rowNum) -> rs.getString("code"), tenantId).stream().findFirst();
    }

    @Override
    public Optional<String> tenantStatus(UUID tenantId) {
        return jdbc.query("select status from tenant where id = ?",
                (rs, rowNum) -> rs.getString("status"), tenantId).stream().findFirst();
    }

    @Override
    public void assignPlan(String tenantCode, String planCode) {
        jdbc.update("update tenant set plan_code = ? where code = ?", planCode, tenantCode);
    }

    @Override
    public Optional<Plan> plan(String code) {
        return jdbc.query("select * from plan where code = ?", (rs, rowNum) -> new Plan(rs.getString("code"),
                rs.getString("name"), rs.getInt("max_entities"), rs.getInt("max_calls_per_month"),
                rs.getLong("monthly_price_cents")), code).stream().findFirst();
    }

    @Override
    public void recordUsage(String tenantCode, String metric, int quantity, String period) {
        UUID tenantId = tenantId(tenantCode);
        int updated = jdbc.update("update metering_record set quantity = quantity + ? "
                + "where tenant_id = ? and metric = ? and period = ?", quantity, tenantId, metric, period);
        if (updated == 0) {
            jdbc.update("insert into metering_record (id, tenant_id, metric, quantity, period) values (?, ?, ?, ?, ?)",
                    UUID.randomUUID(), tenantId, metric, quantity, period);
        }
    }

    @Override
    public Map<String, Integer> usage(String tenantCode, String period) {
        Map<String, Integer> result = new LinkedHashMap<>();
        jdbc.query("select metric, quantity from metering_record where tenant_id = ? and period = ? order by metric",
                rs -> {
                    result.put(rs.getString("metric"), rs.getInt("quantity"));
                }, tenantId(tenantCode), period);
        return result;
    }

    @Override
    public int entityCount(String tenantCode) {
        Integer count = jdbc.queryForObject("select count(*) from logical_entity where tenant_id = ?",
                Integer.class, tenantId(tenantCode));
        return count == null ? 0 : count;
    }

    @Override
    @Transactional
    public Invoice saveInvoice(Invoice invoice) {
        UUID tenantId = tenantId(invoice.tenantCode());
        List<InvoiceState> existing = jdbc.query("select id, status from invoice where tenant_id = ? and period = ?",
                (rs, rowNum) -> new InvoiceState(rs.getObject("id", UUID.class), rs.getString("status")),
                tenantId, invoice.period());
        if (existing.isEmpty()) {
            UUID invoiceId = invoice.id();
            jdbc.update("insert into invoice (id, tenant_id, period, total_cents, status) values (?, ?, ?, ?, ?)",
                    invoiceId, tenantId, invoice.period(), invoice.totalCents(), invoice.status());
            replaceLines(invoiceId, invoice.lines());
            return invoice;
        }
        InvoiceState current = existing.get(0);
        if (Invoice.PAID.equals(current.status()) || Invoice.PROCESSING.equals(current.status())) {
            return findInvoice(invoice.tenantCode(), current.id()).orElse(invoice);
        }
        jdbc.update("update invoice set total_cents = ?, status = ? where id = ?",
                invoice.totalCents(), invoice.status(), current.id());
        replaceLines(current.id(), invoice.lines());
        return new Invoice(current.id(), invoice.tenantCode(), invoice.period(), invoice.lines(),
                invoice.totalCents(), invoice.status());
    }

    private void replaceLines(UUID invoiceId, List<InvoiceLine> lines) {
        jdbc.update("delete from invoice_line where invoice_id = ?", invoiceId);
        for (InvoiceLine line : lines) {
            jdbc.update("insert into invoice_line (invoice_id, metric, quantity, unit_price_cents, amount_cents) "
                            + "values (?, ?, ?, ?, ?)", invoiceId, line.metric(), line.quantity(),
                    line.unitPriceCents(), line.amountCents());
        }
    }

    @Override
    public Optional<Invoice> findInvoice(String tenantCode, UUID id) {
        return jdbc.query("select i.* from invoice i join tenant t on t.id = i.tenant_id "
                        + "where t.code = ? and i.id = ?", invoice(tenantCode), tenantCode, id)
                .stream().findFirst();
    }

    @Override
    public Optional<Invoice> findInvoiceForUpdate(String tenantCode, UUID id) {
        UUID tenantId = tenantId(tenantCode);
        return jdbc.query("select * from invoice where tenant_id = ? and id = ? for update",
                invoice(tenantCode), tenantId, id).stream().findFirst();
    }

    @Override
    public boolean claim(String tenantCode, UUID id) {
        return jdbc.update("update invoice set status = 'PROCESSING' where tenant_id = ? and id = ? "
                + "and status = 'ISSUED'", tenantId(tenantCode), id) == 1;
    }

    @Override
    public boolean markPaid(UUID id) {
        return jdbc.update("update invoice set status = 'PAID' where id = ? and status = 'PROCESSING'", id) == 1;
    }

    @Override
    public boolean release(UUID id, String reason) {
        return jdbc.update("update invoice set status = 'ISSUED' where id = ? and status = 'PROCESSING'", id) == 1;
    }

    @Override
    public List<Invoice> invoices(String tenantCode) {
        return jdbc.query("select * from invoice where tenant_id = ? order by period desc",
                invoice(tenantCode), tenantId(tenantCode));
    }

    private record InvoiceState(UUID id, String status) {
    }

    private RowMapper<Invoice> invoice(String tenantCode) {
        return (rs, rowNum) -> new Invoice(rs.getObject("id", UUID.class), tenantCode, rs.getString("period"),
                lines(rs.getObject("id", UUID.class)), rs.getLong("total_cents"), rs.getString("status"));
    }

    private List<InvoiceLine> lines(UUID invoiceId) {
        return jdbc.query("select * from invoice_line where invoice_id = ?",
                (rs, rowNum) -> new InvoiceLine(rs.getString("metric"), rs.getInt("quantity"),
                        rs.getLong("unit_price_cents"), rs.getLong("amount_cents")), invoiceId);
    }

    private UUID tenantId(String code) {
        return jdbc.queryForObject("select id from tenant where code = ?", UUID.class, code);
    }
}
