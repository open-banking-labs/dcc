package cn.org.openbanking.dcc.app.platform;

import cn.org.openbanking.dcc.domain.platform.Invoice;

/** Replaceable payment port; the platform only depends on this abstraction. */
public interface PaymentGateway {

    record PaymentReceipt(String providerRef, boolean succeeded, String message) {
    }

    PaymentReceipt charge(String tenantCode, Invoice invoice);
}
