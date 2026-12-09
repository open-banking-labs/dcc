package cn.org.openbanking.dcc.app.governance;

import cn.org.openbanking.dcc.domain.governance.QualityRule;
import cn.org.openbanking.dcc.domain.governance.QualityRuleRepository;
import cn.org.openbanking.dcc.domain.governance.RuleScope;
import cn.org.openbanking.dcc.domain.governance.RuleSeverity;
import cn.org.openbanking.dcc.domain.governance.RuleType;
import cn.org.openbanking.dcc.domain.shared.Code;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Create, list and delete quality rules. */
public class QualityRuleUseCase {

    private final QualityRuleRepository rules;

    public QualityRuleUseCase(QualityRuleRepository rules) {
        this.rules = rules;
    }

    public QualityRule create(String code, String scope, String target, String type, String severity,
                              Map<String, Object> params) {
        RuleScope ruleScope = RuleScope.valueOf(scope);
        RuleType ruleType = RuleType.valueOf(type);
        RuleSeverity ruleSeverity = RuleSeverity.valueOf(severity);
        Code targetCode = new Code(target);
        QualityRule rule = code == null || code.isBlank()
                ? QualityRule.create(UUID.randomUUID(), ruleScope, targetCode, ruleType, ruleSeverity, params)
                : QualityRule.create(UUID.randomUUID(), new Code(code), ruleScope, targetCode, ruleType,
                        ruleSeverity, params);
        return rules.save(rule);
    }

    public List<QualityRule> list() {
        return rules.findAll();
    }

    public boolean delete(UUID id) {
        return rules.delete(id);
    }
}
