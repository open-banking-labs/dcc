package cn.org.openbanking.dcc.app.kind;

import cn.org.openbanking.dcc.app.ApplyMode;
import cn.org.openbanking.dcc.app.Definitions;
import cn.org.openbanking.dcc.app.IdGenerator;
import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.app.concept.ApplyUseCase;
import cn.org.openbanking.dcc.app.dictionary.DescribeUseCase;
import cn.org.openbanking.dcc.app.entity.ValidateUseCase;
import cn.org.openbanking.dcc.app.governance.RuleEvaluator;
import cn.org.openbanking.dcc.app.impact.ImpactUseCase;
import cn.org.openbanking.dcc.app.publish.PublishUseCase;
import cn.org.openbanking.dcc.app.search.SearchUseCase;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.catalog.ReferenceCounter;
import cn.org.openbanking.dcc.domain.catalog.ReferenceKind;
import cn.org.openbanking.dcc.domain.model.BreakingRequiresApprovalException;
import cn.org.openbanking.dcc.domain.model.ChangeKind;
import cn.org.openbanking.dcc.domain.model.ChangeRequestProposal;
import cn.org.openbanking.dcc.domain.model.ChangeRequestStore;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.governance.QualityRuleRepository;
import cn.org.openbanking.dcc.domain.platform.EntityQuota;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** All six capabilities for {@link MetadataKind#ENTITY}. */
public final class EntityKindHandler implements ApplyKindHandler, ValidateKindHandler, DescribeKindHandler,
        PublishKindHandler, SearchKindHandler, ImpactKindHandler {

    private final EntityRepository entities;
    private final DictionaryRepository dictionaries;
    private final ReferenceCounter references;
    private final ChangeRequestStore changeRequests;
    private final EntityQuota quota;
    private final QualityRuleRepository rules;
    private final RuleEvaluator evaluator;
    private final IdGenerator ids;
    private final Clock clock;

    public EntityKindHandler(EntityRepository entities, DictionaryRepository dictionaries,
                             ReferenceCounter references, ChangeRequestStore changeRequests, EntityQuota quota,
                             QualityRuleRepository rules, RuleEvaluator evaluator, IdGenerator ids, Clock clock) {
        this.entities = entities;
        this.dictionaries = dictionaries;
        this.references = references;
        this.changeRequests = changeRequests;
        this.quota = quota;
        this.rules = rules;
        this.evaluator = evaluator;
        this.ids = ids;
        this.clock = clock;
    }

    @Override
    public MetadataKind kind() {
        return MetadataKind.ENTITY;
    }

    @Override
    public ApplyUseCase.Result apply(ApplyUseCase.Command cmd) {
        Map<String, Object> payload = cmd.payload();
        Code code = Definitions.code(payload, "code");
        if (cmd.mode() == ApplyMode.CREATE) {
            quota.assertCanCreateEntity();
            LogicalEntity created = Definitions.entity(payload, ids.next(), entities, null);
            LogicalEntity saved = entities.save(created);
            return new ApplyUseCase.Result(saved.code().value(), saved.version().toString(), saved.status().name(),
                    null, null);
        }

        String versionText = Definitions.text(payload, "baseVersion", null);
        LogicalEntity base = (versionText == null
                ? entities.findCurrent(code)
                : entities.find(code, SemVer.parse(versionText)))
                .orElseThrow(() -> new NotFoundException("Entity not found: " + code.value()));

        List<Code> removals = removals(payload, base);
        List<LogicalField> additions = additions(payload, base).stream()
                .map(field -> Definitions.field(field, entities))
                .toList();

        // Classify every change against the original snapshot. A compatible field applied earlier
        // in the same request must never turn a published base into a draft for the next field.
        ChangeRequestProposal blocking = breakingProposal(base, removals, additions);
        if (blocking != null) {
            return breaking(blocking, cmd.message());
        }

        LogicalEntity current = base;
        for (Code fieldCode : removals) {
            try {
                var decision = current.removeField(fieldCode, proposal -> false);
                if (decision.kind() == ChangeKind.BREAKING) {
                    return breaking(proposal(base, "REMOVE_FIELD", fieldCode), cmd.message());
                }
                current = decision.entity();
            } catch (BreakingRequiresApprovalException error) {
                return breaking(proposalOf(error), cmd.message());
            }
        }
        for (LogicalField field : additions) {
            try {
                var decision = current.addField(field);
                if (decision.kind() == ChangeKind.BREAKING) {
                    return breaking(proposal(base, "ADD_FIELD", field), cmd.message());
                }
                current = decision.entity();
            } catch (BreakingRequiresApprovalException error) {
                return breaking(proposalOf(error), cmd.message());
            }
        }
        LogicalEntity saved = entities.save(current);
        return new ApplyUseCase.Result(saved.code().value(), saved.version().toString(), saved.status().name(),
                ChangeKind.COMPATIBLE, null);
    }

    private static ChangeRequestProposal breakingProposal(LogicalEntity base, List<Code> removals,
                                                          List<LogicalField> additions) {
        if (!base.status().isPublished()) {
            return null;
        }
        if (!removals.isEmpty()) {
            return proposal(base, "REMOVE_FIELD", removals.get(0));
        }
        return additions.stream().filter(LogicalField::required).findFirst()
                .map(field -> proposal(base, "ADD_REQUIRED_FIELD", field))
                .orElse(null);
    }

    private ApplyUseCase.Result breaking(ChangeRequestProposal proposal, String message) {
        UUID changeRequestId = changeRequests.save(proposal, message, clock.instant());
        return new ApplyUseCase.Result(proposal.targetCode().value(), proposal.fromVersion().toString(),
                "PENDING_APPROVAL", ChangeKind.BREAKING, changeRequestId.toString());
    }

    private static ChangeRequestProposal proposalOf(BreakingRequiresApprovalException error) {
        Object proposal = error.details().get("proposal");
        if (proposal instanceof ChangeRequestProposal changeRequest) {
            return changeRequest;
        }
        throw new ValidationFailedException("Breaking change carries no proposal", "proposal");
    }

    private static ChangeRequestProposal proposal(LogicalEntity entity, String operation, Code fieldCode) {
        Map<String, Object> diff = new LinkedHashMap<>();
        diff.put("op", operation);
        if (fieldCode != null) {
            diff.put("fieldCode", fieldCode.value());
        }
        return new ChangeRequestProposal(entity.code(), entity.version(), ChangeKind.BREAKING, diff, "PENDING");
    }

    /** A field addition is only executable if the diff carries the complete field definition. */
    private static ChangeRequestProposal proposal(LogicalEntity entity, String operation, LogicalField field) {
        Map<String, Object> diff = new LinkedHashMap<>();
        diff.put("op", operation);
        diff.put("fieldCode", field.code().value());
        diff.put("field", field.definition());
        return new ChangeRequestProposal(entity.code(), entity.version(), ChangeKind.BREAKING, diff, "PENDING");
    }

    private static List<Code> removals(Map<String, Object> payload, LogicalEntity base) {
        if (payload.containsKey("removeFields")) {
            return Definitions.asList(payload.get("removeFields")).stream()
                    .map(EntityKindHandler::fieldCode).toList();
        }
        if (payload.containsKey("fields")) {
            Set<String> present = fieldCodes(payload.get("fields"));
            return base.fields().stream().map(LogicalField::code)
                    .filter(code -> !present.contains(code.value())).toList();
        }
        return List.of();
    }

    private static List<Map<String, Object>> additions(Map<String, Object> payload, LogicalEntity base) {
        if (payload.containsKey("addFields")) {
            return maps(payload.get("addFields"));
        }
        if (payload.containsKey("fields")) {
            Set<String> existing = base.fields().stream().map(field -> field.code().value())
                    .collect(Collectors.toSet());
            return maps(payload.get("fields")).stream()
                    .filter(field -> !existing.contains(Definitions.text(field, "code", null)))
                    .toList();
        }
        return List.of();
    }

    private static List<Map<String, Object>> maps(Object value) {
        return Definitions.asList(value).stream().map(Definitions::asMap).toList();
    }

    private static Set<String> fieldCodes(Object value) {
        return maps(value).stream().map(field -> Definitions.text(field, "code", null))
                .filter(code -> code != null).collect(Collectors.toSet());
    }

    private static Code fieldCode(Object value) {
        if (value instanceof Map<?, ?>) {
            return Definitions.code(Definitions.asMap(value), "code");
        }
        return new Code(String.valueOf(value));
    }

    @Override
    public ValidateUseCase.Result validate(ValidateUseCase.Command cmd) {
        return KindHandlerSupport.validate(() -> evaluate(Definitions.entity(cmd.payload(), UUID.randomUUID(),
                entities, cmd.baseVersion())));
    }

    private void evaluate(LogicalEntity entity) {
        if (rules == null || evaluator == null) {
            return;
        }
        Map<String, DictionaryItem> upstream = new LinkedHashMap<>();
        for (var field : entity.fields()) {
            if (field.dictionaryCode() != null) {
                dictionaries.findByCode(field.dictionaryCode())
                        .ifPresent(item -> upstream.put(item.code().value(), item));
            }
        }
        evaluator.evaluate(entity, rules.findAll(), upstream, Map.of());
    }

    @Override
    public DescribeUseCase.Result describe(DescribeUseCase.Command cmd) {
        Code code = new Code(cmd.code());
        LogicalEntity entity = (cmd.version() == null || cmd.version().isBlank()
                ? entities.findCurrent(code)
                : entities.find(code, SemVer.parse(cmd.version())))
                .orElseThrow(() -> new NotFoundException("Entity not found: " + code.value()));

        Map<String, DescribeUseCase.DictionaryRef> refs = new LinkedHashMap<>();
        List<DescribeUseCase.FieldView> fields = new ArrayList<>();
        for (LogicalField field : entity.fields()) {
            DescribeUseCase.DictionaryRef ref = null;
            if (field.dictionaryCode() != null) {
                DictionaryItem item = dictionaries.findByCode(field.dictionaryCode())
                        .orElseThrow(() -> new NotFoundException(
                                "Dictionary item not found: " + field.dictionaryCode().value()));
                ref = KindHandlerSupport.ref(item);
                refs.putIfAbsent(item.code().value(), ref);
            }
            fields.add(new DescribeUseCase.FieldView(field.code().value(), field.name(),
                    field.dictionaryCode() == null ? null : field.dictionaryCode().value(),
                    ref != null ? ref.dataType() : field.inlineType().name(), field.required(), field.length(),
                    field.precision(), field.scale(), field.sensitivity().name(), field.identity(),
                    field.derivedExpression(), ref));
        }
        return new DescribeUseCase.Result(MetadataKind.ENTITY, entity.code().value(), entity.name(),
                entity.status().name(), entity.version().toString(), entity.description(), List.of(), null, null,
                null, List.copyOf(fields), List.copyOf(refs.values()));
    }

    @Override
    public PublishUseCase.Result publish(String code) {
        Code target = new Code(code);
        LogicalEntity entity = entities.findCurrent(target)
                .orElseThrow(() -> new NotFoundException("Entity not found: " + code));
        LogicalEntity active = entities.save(entity.publish());
        return new PublishUseCase.Result(active.code().value(), active.status().name(),
                active.version().toString());
    }

    @Override
    public List<SearchUseCase.Hit> search(String query, int limit) {
        List<SearchUseCase.Hit> hits = new ArrayList<>();
        for (LogicalEntity entity : entities.search(query, limit)) {
            double score = KindHandlerSupport.score(query, entity.code().value(), entity.name(),
                    entity.description());
            if (score > 0) {
                hits.add(new SearchUseCase.Hit(MetadataKind.ENTITY.name(), entity.code().value(), entity.name(),
                        entity.description() == null ? entity.name() : entity.description(),
                        entity.status().name(), references.countFrom(ReferenceKind.MATERIALIZATION, entity.code()),
                        score));
            }
        }
        return hits;
    }

    @Override
    public ImpactUseCase.Result impact(ImpactUseCase.Command cmd) {
        Code code = new Code(cmd.code().trim());
        if (entities.findCurrent(code).isEmpty()) {
            throw new NotFoundException("Entity not found: " + code.value());
        }
        return KindHandlerSupport.impacts(references.to(code), cmd.change());
    }
}
