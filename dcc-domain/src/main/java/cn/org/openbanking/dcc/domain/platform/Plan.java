package cn.org.openbanking.dcc.domain.platform;

/** Tenant plan: hard limits and list price. */
public record Plan(String code, String name, int maxEntities, int maxCallsPerMonth, long monthlyPriceCents) {
}
