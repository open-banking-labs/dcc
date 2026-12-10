package cn.org.openbanking.dcc.adapter.web;

/**
 * HTTP surface prefixes, the single place a controller may spell them. The version policy behind
 * these values lives in {@code docs/adr/0014-api-versioning.md}: only {@link #V1} carries a
 * semantic contract version, while {@link #ADMIN} is the platform plane with its own lifecycle.
 */
public final class ApiPaths {

    /** Versioned metadata contract shared by the console, agents, and MCP bridging (ADR-0014). */
    public static final String V1 = "/api/v1";

    /**
     * Platform plane — tenants, plans, metering, billing (ADR-0007). It is deliberately not nested
     * under {@link #V1}: its lifecycle follows the platform, not the metadata contract.
     */
    public static final String ADMIN = "/api/admin";

    private ApiPaths() {
    }
}
