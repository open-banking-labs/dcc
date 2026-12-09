package cn.org.openbanking.dcc.domain.platform;

public record InvoiceLine(String metric, int quantity, long unitPriceCents, long amountCents) {

    public static InvoiceLine of(String metric, int quantity, long unitPriceCents) {
        return new InvoiceLine(metric, quantity, unitPriceCents, quantity * unitPriceCents);
    }
}
