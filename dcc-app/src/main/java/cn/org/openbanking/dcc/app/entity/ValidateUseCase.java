package cn.org.openbanking.dcc.app.entity;

import cn.org.openbanking.dcc.app.Definitions;
import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryCatalog;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.model.BreakingRequiresApprovalException;
import cn.org.openbanking.dcc.domain.model.ChangeKind;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.governance.QualityRule;
import cn.org.openbanking.dcc.domain.governance.QualityRuleRepository;
import cn.org.openbanking.dcc.app.governance.RuleEvaluator;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Checks a candidate definition by building it with the same factories apply uses; never writes. */
public class ValidateUseCase {

    public record Command(MetadataKind kind, Map<String, Object> payload, String baseVersion) {
    }

    public record Violation(String code, String path, String message, String fix) {
    }

    public record Result(boolean valid, ChangeKind changeKind, List<Violation> violations, List<String> warnings) {
    }

    private final ConceptRepository concepts;
    private final DictionaryRepository dictionaries;
    private final EntityRepository entities;
    private final QualityRuleRepository rules;
    private final RuleEvaluator evaluator;

    public ValidateUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities) {
        this(concepts, dictionaries, entities, null, null);
    }

    public ValidateUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities,
                           QualityRuleRepository rules) {
        this(concepts, dictionaries, entities, rules, null);
    }

    public ValidateUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities,
                           QualityRuleRepository rules, RuleEvaluator evaluator) {
        this.concepts = concepts;
        this.dictionaries = dictionaries;
        this.entities = entities;
        this.rules = rules;
        this.evaluator = evaluator;
    }

    @Transactional(readOnly = true)
    public Result execute(Command command) {
        if (command.kind() == null) {
            throw new ValidationFailedException("kind is required", "kind");
        }
        if (command.payload() == null) {
            throw new ValidationFailedException("payload is required", "payload");
        }
        List<Violation> violations = new ArrayList<>();
        ChangeKind changeKind = null;
        try {
            build(command, dictionaries);
        } catch (DomainException error) {
            if (error instanceof BreakingRequiresApprovalException) {
                changeKind = ChangeKind.BREAKING;
            }
            violations.addAll(violations(error));
        }
        return new Result(violations.isEmpty(), changeKind, List.copyOf(violations), List.of());
    }

    private void build(Command command, DictionaryCatalog dictionaryCatalog) {
        switch (command.kind()) {
            case CONCEPT -> Definitions.concept(command.payload(), java.util.UUID.randomUUID(), concepts);
            case DICTIONARY -> Definitions.dictionary(command.payload(), java.util.UUID.randomUUID(), dictionaryCatalog);
            case ENTITY -> evaluate(Definitions.entity(command.payload(), java.util.UUID.randomUUID(), entities,
                    command.baseVersion()));
        }
    }

    private void evaluate(LogicalEntity entity) {
        if (rules == null || evaluator == null) {
            return;
        }
        Map<String, DictionaryItem> upstream = new java.util.LinkedHashMap<>();
        for (var field : entity.fields()) {
            if (field.dictionaryCode() != null) {
                dictionaries.findByCode(field.dictionaryCode())
                        .ifPresent(item -> upstream.put(item.code().value(), item));
            }
        }
        evaluator.evaluate(entity, rules.findAll(), upstream, Map.of());
    }

    private static List<Violation> violations(DomainException error) {
        String path = path(error);
        Object reported = error.details().get("violations");
        if (reported instanceof List<?> items && !items.isEmpty()) {
            return items.stream()
                    .map(item -> new Violation(error.code(), path, String.valueOf(item), fix(error.code())))
                    .toList();
        }
        return List.of(new Violation(error.code(), path, error.getMessage(), fix(error.code())));
    }

    private static String path(DomainException error) {
        Object value = error.details().get("path");
        if (value == null) {
            value = error.details().get("violation");
        }
        if (value instanceof String text && !text.isBlank()) {
            return text;
        }
        Object field = error.details().get("fieldCode");
        if (field instanceof String text && !text.isBlank()) {
            return "fields." + text;
        }
        return error.code().equals("IDENTITY_AMBIGUOUS") ? "fields" : "payload";
    }

    private static String fix(String code) {
        return switch (code) {
            case "IDENTITY_AMBIGUOUS" -> "mark exactly one field as identity=true";
            case "IDENTITY_FIELD_INVALID" -> "identity fields must be required and not derived";
            case "CODE_DUPLICATE" -> "reuse the existing code or choose another";
            case "CONSTRAINT_LOOSER" -> "tighten the field constraint to the upstream dictionary";
            case "FIELD_DICTIONARY_MISSING" -> "add dictionaryCode or inlineType plus derivedExpression";
            case "FIELD_TYPE_AMBIGUOUS" -> "choose either dictionaryCode or inlineType";
            case "BREAKING_REQUIRES_APPROVAL" -> "submit a ChangeRequest and wait for approval";
            default -> "see message";
        };
    }
}
