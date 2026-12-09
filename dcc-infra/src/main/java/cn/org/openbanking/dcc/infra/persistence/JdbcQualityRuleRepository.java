package cn.org.openbanking.dcc.infra.persistence;

import cn.org.openbanking.dcc.domain.governance.QualityRule;
import cn.org.openbanking.dcc.domain.governance.QualityRuleRepository;
import cn.org.openbanking.dcc.domain.governance.RuleScope;
import cn.org.openbanking.dcc.domain.governance.RuleSeverity;
import cn.org.openbanking.dcc.domain.governance.RuleType;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcQualityRuleRepository implements QualityRuleRepository {

    private final JdbcTemplate jdbc;
    private final TenantProvider tenants;
    private final ObjectMapper mapper = new ObjectMapper();

    public JdbcQualityRuleRepository(JdbcTemplate jdbc, TenantProvider tenants) {
        this.jdbc = jdbc;
        this.tenants = tenants;
    }

    @Override
    public QualityRule save(QualityRule rule) {
        jdbc.update("insert into quality_rule (id, tenant_id, code, scope, target_code, rule_type, severity, params) "
                        + "values (?, ?, ?, ?, ?, ?, ?, ?)",
                rule.id(), tenants.current().value(), rule.code().value(), rule.scope().name(),
                rule.target().value(), rule.type().name(), rule.severity().name(), write(rule.params()));
        return rule;
    }

    @Override
    public Optional<QualityRule> findById(UUID id) {
        List<QualityRule> rows = jdbc.query("select * from quality_rule where tenant_id = ? and id = ?",
                mapper(), tenants.current().value(), id);
        return rows.stream().findFirst();
    }

    @Override
    public List<QualityRule> findAll() {
        return jdbc.query("select * from quality_rule where tenant_id = ? order by code",
                mapper(), tenants.current().value());
    }

    @Override
    public List<QualityRule> findFor(String targetCode) {
        return jdbc.query("select * from quality_rule where tenant_id = ? and target_code = ? order by code",
                mapper(), tenants.current().value(), targetCode);
    }

    @Override
    public boolean delete(UUID id) {
        return jdbc.update("delete from quality_rule where tenant_id = ? and id = ?",
                tenants.current().value(), id) > 0;
    }

    private org.springframework.jdbc.core.RowMapper<QualityRule> mapper() {
        return (rs, rowNum) -> QualityRule.create(rs.getObject("id", UUID.class), new Code(rs.getString("code")),
                RuleScope.valueOf(rs.getString("scope")), new Code(rs.getString("target_code")),
                RuleType.valueOf(rs.getString("rule_type")), RuleSeverity.valueOf(rs.getString("severity")),
                read(rs.getString("params")));
    }

    private String write(Map<String, Object> params) {
        try {
            return mapper.writeValueAsString(params);
        } catch (Exception e) {
            throw new IllegalStateException("cannot serialize rule params", e);
        }
    }

    private Map<String, Object> read(String json) {
        try {
            return mapper.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception e) {
            throw new IllegalStateException("cannot parse rule params", e);
        }
    }
}
