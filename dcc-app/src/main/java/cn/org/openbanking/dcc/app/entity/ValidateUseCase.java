package cn.org.openbanking.dcc.app.entity;

import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.app.governance.RuleEvaluator;
import cn.org.openbanking.dcc.app.kind.HandlerRegistry;
import cn.org.openbanking.dcc.app.kind.KindRegistries;
import cn.org.openbanking.dcc.app.kind.ValidateKindHandler;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.governance.QualityRuleRepository;
import cn.org.openbanking.dcc.domain.model.ChangeKind;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/** Kind-specific validation lives in {@link ValidateKindHandler}s; this use case only routes. */
public class ValidateUseCase {

    public record Command(MetadataKind kind, Map<String, Object> payload, String baseVersion) {
    }

    public record Violation(String code, String path, String message, String fix) {
    }

    public record Result(boolean valid, ChangeKind changeKind, List<Violation> violations, List<String> warnings) {
    }

    private final HandlerRegistry<ValidateKindHandler> handlers;

    public ValidateUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities) {
        this(concepts, dictionaries, entities, null, null);
    }

    public ValidateUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities,
                           QualityRuleRepository rules) {
        this(concepts, dictionaries, entities, rules, null);
    }

    public ValidateUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities,
                           QualityRuleRepository rules, RuleEvaluator evaluator) {
        this(KindRegistries.of(concepts, dictionaries, entities, null, null, null, rules, evaluator, null, null)
                .validate());
    }

    public ValidateUseCase(HandlerRegistry<ValidateKindHandler> handlers) {
        this.handlers = handlers;
    }

    @Transactional(readOnly = true)
    public Result execute(Command command) {
        if (command.kind() == null) {
            throw new ValidationFailedException("kind is required", "kind");
        }
        if (command.payload() == null) {
            throw new ValidationFailedException("payload is required", "payload");
        }
        return handlers.require(command.kind()).validate(command);
    }
}
