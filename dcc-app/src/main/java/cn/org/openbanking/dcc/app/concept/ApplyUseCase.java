package cn.org.openbanking.dcc.app.concept;

import cn.org.openbanking.dcc.app.ApplyMode;
import cn.org.openbanking.dcc.app.Definitions;
import cn.org.openbanking.dcc.app.IdGenerator;
import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.domain.platform.EntityQuota;
import cn.org.openbanking.dcc.app.SystemIdGenerator;
import cn.org.openbanking.dcc.domain.catalog.Concept;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.model.BreakingRequiresApprovalException;
import cn.org.openbanking.dcc.domain.model.ChangeKind;
import cn.org.openbanking.dcc.domain.model.ChangeRequestProposal;
import cn.org.openbanking.dcc.domain.model.ChangeRequestStore;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.model.VersionDecision;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Single write entry point. COMPATIBLE saves a new version; BREAKING only writes a ChangeRequest. */
public class ApplyUseCase {

    public record Command(MetadataKind kind, Map<String, Object> payload, ApplyMode mode, String message) {
    }

    public record Result(String code, String version, String status, ChangeKind changeKind,
                         String changeRequestId) {
    }

    private final ConceptRepository concepts;
    private final DictionaryRepository dictionaries;
    private final EntityRepository entities;
    private final ChangeRequestStore changeRequests;
    private final EntityQuota quota;
    private final IdGenerator ids;
    private final Clock clock;

    public ApplyUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities,
                        ChangeRequestStore changeRequests) {
        this(concepts, dictionaries, entities, changeRequests, () -> { });
    }

    public ApplyUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities,
                        ChangeRequestStore changeRequests, EntityQuota quota) {
        this(concepts, dictionaries, entities, changeRequests, quota, new SystemIdGenerator(), Clock.systemUTC());
    }

    public ApplyUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities,
                        ChangeRequestStore changeRequests, IdGenerator ids, Clock clock) {
        this(concepts, dictionaries, entities, changeRequests, () -> { }, ids, clock);
    }

    public ApplyUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities,
                        ChangeRequestStore changeRequests, EntityQuota quota, IdGenerator ids, Clock clock) {
        this.concepts = concepts;
        this.dictionaries = dictionaries;
        this.entities = entities;
        this.changeRequests = changeRequests;
        this.quota = quota;
        this.ids = ids;
        this.clock = clock;
    }

    @Transactional
    public Result execute(Command command) {
        if (command.kind() == null) {
            throw new ValidationFailedException("kind is required", "kind");
        }
        if (command.mode() == null) {
            throw new ValidationFailedException("mode is required", "mode");
        }
        if (command.payload() == null) {
            throw new ValidationFailedException("payload is required", "payload");
        }
        if (command.message() == null || command.message().isBlank()) {
            throw new ValidationFailedException("message is required", "message");
        }
        return switch (command.kind()) {
            case CONCEPT -> applyConcept(command);
            case DICTIONARY -> applyDictionary(command);
            case ENTITY -> applyEntity(command);
        };
    }

    private Result applyConcept(Command command) {
        Code code = Definitions.code(command.payload(), "code");
        Concept concept;
        if (command.mode() == ApplyMode.CREATE) {
            concept = Definitions.concept(command.payload(), ids.next(), concepts);
        } else {
            Concept existing = concepts.findByCode(code)
                    .orElseThrow(() -> new NotFoundException("Concept not found: " + code.value()));
            concept = Definitions.extendConcept(command.payload(), existing, concepts);
        }
        Concept saved = concepts.save(concept);
        return new Result(saved.code().value(), null, saved.status().name(), null, null);
    }

    private Result applyDictionary(Command command) {
        Code code = Definitions.code(command.payload(), "code");
        DictionaryItem item;
        if (command.mode() == ApplyMode.CREATE) {
            item = Definitions.dictionary(command.payload(), ids.next(), dictionaries);
        } else {
            DictionaryItem existing = dictionaries.findByCode(code)
                    .orElseThrow(() -> new NotFoundException("Dictionary not found: " + code.value()));
            item = Definitions.extendDictionary(command.payload(), existing, dictionaries);
        }
        DictionaryItem saved = dictionaries.save(item);
        return new Result(saved.code().value(), null, saved.status().name(), null, null);
    }

    private Result applyEntity(Command command) {
        Map<String, Object> payload = command.payload();
        Code code = Definitions.code(payload, "code");
        if (command.mode() == ApplyMode.CREATE) {
            quota.assertCanCreateEntity();
            LogicalEntity created = Definitions.entity(payload, ids.next(), entities, null);
            LogicalEntity saved = entities.save(created);
            return new Result(saved.code().value(), saved.version().toString(), saved.status().name(), null, null);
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
            return breaking(blocking, command.message());
        }

        LogicalEntity current = base;
        for (Code fieldCode : removals) {
            try {
                VersionDecision decision = current.removeField(fieldCode, proposal -> false);
                if (decision.kind() == ChangeKind.BREAKING) {
                    return breaking(proposal(base, "REMOVE_FIELD", fieldCode), command.message());
                }
                current = decision.entity();
            } catch (BreakingRequiresApprovalException error) {
                return breaking(proposalOf(error), command.message());
            }
        }
        for (LogicalField field : additions) {
            try {
                VersionDecision decision = current.addField(field);
                if (decision.kind() == ChangeKind.BREAKING) {
                    return breaking(proposal(base, "ADD_FIELD", field.code()), command.message());
                }
                current = decision.entity();
            } catch (BreakingRequiresApprovalException error) {
                return breaking(proposalOf(error), command.message());
            }
        }
        LogicalEntity saved = entities.save(current);
        return new Result(saved.code().value(), saved.version().toString(), saved.status().name(),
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
                .map(field -> proposal(base, "ADD_REQUIRED_FIELD", field.code()))
                .orElse(null);
    }

    private Result breaking(ChangeRequestProposal proposal, String message) {
        UUID changeRequestId = changeRequests.save(proposal, message, clock.instant());
        return new Result(proposal.targetCode().value(), proposal.fromVersion().toString(), "PENDING_APPROVAL",
                ChangeKind.BREAKING, changeRequestId.toString());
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

    private static List<Code> removals(Map<String, Object> payload, LogicalEntity base) {
        if (payload.containsKey("removeFields")) {
            return Definitions.asList(payload.get("removeFields")).stream()
                    .map(ApplyUseCase::fieldCode).toList();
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
}
