package cn.org.openbanking.dcc.app.platform;

import cn.org.openbanking.dcc.domain.platform.Invoice;

/** Replaceable payment port; the platform only depends on this abstraction. */
public interface PaymentGateway {

    record PaymentReceipt(String providerRef, boolean succeeded, String message) {
    }

    PaymentReceipt charge(String tenantCode, Invoice invoice);

    /**
     * Idempotent charge: gateways must deduplicate by {@code idempotencyKey} so a retry after an
     * ambiguous failure cannot debit the tenant twice. Legacy gateways that only implement
     * {@link #charge(String, Invoice)} remain source compatible but do not get the key.
     */
    default PaymentReceipt charge(String tenantCode, Invoice invoice, String idempotencyKey) {
        return charge(tenantCode, invoice);
    }
}
