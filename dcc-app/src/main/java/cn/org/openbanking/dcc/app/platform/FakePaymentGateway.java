package cn.org.openbanking.dcc.app.platform;

import cn.org.openbanking.dcc.domain.platform.Invoice;

import java.util.UUID;

/** Default offline gateway: positive amounts succeed, non-positive amounts are rejected. */
public class FakePaymentGateway implements PaymentGateway {

    @Override
    public PaymentReceipt charge(String tenantCode, Invoice invoice) {
        return charge(tenantCode, invoice, invoice.id().toString());
    }

    @Override
    public PaymentReceipt charge(String tenantCode, Invoice invoice, String idempotencyKey) {
        String providerRef = "fake-" + UUID.randomUUID();
        if (invoice.totalCents() > 0) {
            return new PaymentReceipt(providerRef, true, "Fake payment accepted");
        }
        return new PaymentReceipt(providerRef, false, "Invoice amount must be positive");
    }
}
