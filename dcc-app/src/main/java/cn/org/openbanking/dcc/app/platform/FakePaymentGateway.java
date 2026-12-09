package cn.org.openbanking.dcc.app.platform;

import cn.org.openbanking.dcc.domain.platform.Invoice;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Default offline gateway: positive amounts succeed, non-positive amounts are rejected. */
@Component
public class FakePaymentGateway implements PaymentGateway {

    @Override
    public PaymentReceipt charge(String tenantCode, Invoice invoice) {
        String providerRef = "fake-" + UUID.randomUUID();
        if (invoice.totalCents() > 0) {
            return new PaymentReceipt(providerRef, true, "Fake payment accepted");
        }
        return new PaymentReceipt(providerRef, false, "Invoice amount must be positive");
    }
}
