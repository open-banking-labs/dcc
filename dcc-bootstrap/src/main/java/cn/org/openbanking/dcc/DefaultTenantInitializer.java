package cn.org.openbanking.dcc;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/** Idempotent platform-data seed; the schema itself belongs to Flyway. */
@Configuration(proxyBeanMethods = false)
public class DefaultTenantInitializer {

    private static final String INSERT = """
            insert into tenant (id, code, name, status, created_at)
            select ?, ?, ?, 'ACTIVE', now()
            where not exists (select 1 from tenant where code = ?)
            """;

    @Bean
    public ApplicationRunner insertDefaultTenant(JdbcTemplate jdbc) {
        return args -> jdbc.update(INSERT, java.util.UUID.fromString(DccApplication.DEFAULT_TENANT_ID),
                "default", "Default tenant", "default");
    }
}
