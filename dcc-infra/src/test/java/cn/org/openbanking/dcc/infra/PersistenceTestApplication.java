package cn.org.openbanking.dcc.infra;

import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/** Test-only application context: dcc-infra ships no production Spring Boot entry point. */
@SpringBootConfiguration(proxyBeanMethods = false)
@EnableAutoConfiguration
@ComponentScan(basePackages = "cn.org.openbanking.dcc.infra.persistence")
@EntityScan(basePackages = "cn.org.openbanking.dcc.infra.persistence.entity")
@EnableJpaRepositories(basePackages = "cn.org.openbanking.dcc.infra.persistence.repo")
public class PersistenceTestApplication {

    @Bean
    FixedTenantProvider fixedTenantProvider() {
        return new FixedTenantProvider();
    }

    public static final class FixedTenantProvider implements TenantProvider {

        public static final TenantId TENANT_A = TenantId.of("11111111-1111-4111-8111-111111111111");
        public static final TenantId TENANT_B = TenantId.of("22222222-2222-4222-8222-222222222222");

        private volatile TenantId current = TENANT_A;

        @Override
        public TenantId current() {
            return current;
        }

        public void set(TenantId tenantId) {
            this.current = tenantId;
        }
    }
}
