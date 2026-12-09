package cn.org.openbanking.dcc.domain.platform;

/**
 * Enforces the tenant's plan limit when a new entity is created. Implemented in infrastructure;
 * the domain only defines the contract so the use case stays transport- and store-agnostic.
 */
public interface EntityQuota {

    void assertCanCreateEntity();
}
