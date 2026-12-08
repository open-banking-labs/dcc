package cn.org.openbanking.dcc;

import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.ManagementWebSecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerAutoConfiguration;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.web.OAuth2ResourceServerWebSecurityAutoConfiguration;
import org.springframework.context.annotation.Bean;

/** Single application exposing /api and /mcp. Authentication is out of scope for 004-adapters. */
@SpringBootApplication(exclude = {
        SecurityAutoConfiguration.class,
        UserDetailsServiceAutoConfiguration.class,
        ManagementWebSecurityAutoConfiguration.class,
        ServletWebSecurityAutoConfiguration.class,
        OAuth2ResourceServerAutoConfiguration.class,
        OAuth2ResourceServerWebSecurityAutoConfiguration.class
})
public class DccApplication {

    public static final String DEFAULT_TENANT_ID = "00000000-0000-0000-0000-000000000001";

    public static void main(String[] args) {
        SpringApplication.run(DccApplication.class, args);
    }

    @Bean
    public TenantProvider defaultTenantProvider() {
        TenantId tenant = TenantId.of(DEFAULT_TENANT_ID);
        return () -> tenant;
    }
}
