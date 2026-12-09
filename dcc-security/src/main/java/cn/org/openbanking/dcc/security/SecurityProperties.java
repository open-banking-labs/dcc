package cn.org.openbanking.dcc.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Mode and claim names for the DCC security layer. */
@ConfigurationProperties(prefix = "dcc.security")
public class SecurityProperties {

    public enum Mode { DEV, JWT }

    private Mode mode = Mode.DEV;
    private String devTenantId = "00000000-0000-0000-0000-000000000001";
    private Jwt jwt = new Jwt();

    public Mode getMode() {
        return mode;
    }

    public void setMode(Mode mode) {
        this.mode = mode;
    }

    public String getDevTenantId() {
        return devTenantId;
    }

    public void setDevTenantId(String devTenantId) {
        this.devTenantId = devTenantId;
    }

    public Jwt getJwt() {
        return jwt;
    }

    public void setJwt(Jwt jwt) {
        this.jwt = jwt;
    }

    public static final class Jwt {

        private String secret;
        private String issuer;
        private String tenantClaim = "tenant_id";

        public String getSecret() {
            return secret;
        }

        public void setSecret(String secret) {
            this.secret = secret;
        }

        public String getIssuer() {
            return issuer;
        }

        public void setIssuer(String issuer) {
            this.issuer = issuer;
        }

        public String getTenantClaim() {
            return tenantClaim;
        }

        public void setTenantClaim(String tenantClaim) {
            this.tenantClaim = tenantClaim;
        }
    }
}
