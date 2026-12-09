package cn.org.openbanking.dcc.app.governance;

import org.springframework.stereotype.Component;

/**
 * Spring-visible rule evaluator. The evaluation algorithm stays in dcc-domain; this bean only
 * makes it injectable (and mockable) from the use case layer.
 */
@Component
public class RuleEvaluator extends cn.org.openbanking.dcc.domain.governance.RuleEvaluator {
}
