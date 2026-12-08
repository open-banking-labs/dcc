package cn.org.openbanking.dcc.domain.shared;

/**
 * Supplies the tenant of the current call. Implemented by the security/infrastructure layer and
 * injected into repositories; the domain never reads it directly.
 */
public interface TenantProvider {

    TenantId current();
}
