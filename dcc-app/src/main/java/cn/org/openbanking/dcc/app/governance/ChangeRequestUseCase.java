package cn.org.openbanking.dcc.app.governance;

import cn.org.openbanking.dcc.app.Definitions;
import cn.org.openbanking.dcc.domain.governance.AuditLog;
import cn.org.openbanking.dcc.domain.governance.ChangeRequest;
import cn.org.openbanking.dcc.domain.governance.ChangeRequestRepository;
import cn.org.openbanking.dcc.domain.governance.ChangeRequestStatus;
import cn.org.openbanking.dcc.domain.governance.DecisionPayload;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** List, approve and reject breaking-change requests. */
public class ChangeRequestUseCase {

    private final ChangeRequestRepository requests;
    private final EntityRepository entities;
    private final AuditLog audit;
    private final RuleEvaluator evaluator;

    public ChangeRequestUseCase(ChangeRequestRepository requests, EntityRepository entities, AuditLog audit) {
        this(requests, entities, audit, null);
    }

    /** The evaluator is injected for approval-time rule checks; approval semantics stay unchanged. */
    public ChangeRequestUseCase(ChangeRequestRepository requests, EntityRepository entities, AuditLog audit,
                                RuleEvaluator evaluator) {
        this.requests = requests;
        this.entities = entities;
        this.audit = audit;
        this.evaluator = evaluator;
    }

    RuleEvaluator evaluator() {
        return evaluator;
    }

    public List<ChangeRequest> list(ChangeRequestStatus status) {
        return status == null ? requests.findAll() : requests.findByStatus(status);
    }

    @Transactional
    public ChangeRequest approve(UUID id, String actor, String note) {
        ChangeRequest request = load(id);
        ChangeRequest approved = request.approve(new DecisionPayload(actor, Instant.now(), note));
        applyDiff(request);
        requests.save(approved);
        audit.record(actor, "APPROVE", request.targetType(), request.target().value(), request.diffSummary());
        return approved;
    }

    @Transactional
    public ChangeRequest reject(UUID id, String actor, String note) {
        ChangeRequest request = load(id);
        ChangeRequest rejected = request.reject(actor, Instant.now());
        requests.save(rejected);
        audit.record(actor, "REJECT", request.targetType(), request.target().value(), note);
        return rejected;
    }

    private ChangeRequest load(UUID id) {
        return requests.findById(id)
                .orElseThrow(() -> new NotFoundException("Change request not found: " + id));
    }

    /**
     * Applies the approved diff. Every op is dispatched explicitly; an op this use case does not
     * understand fails the whole transaction instead of silently approving an unapplied change.
     */
    private void applyDiff(ChangeRequest request) {
        Map<String, Object> diff = request.diff();
        String op = Definitions.text(diff, "op", null);
        if (op == null) {
            throw new ValidationFailedException("Change request diff has no op", "op");
        }
        LogicalEntity entity = entities.findCurrent(request.target())
                .orElseThrow(() -> new NotFoundException("Entity not found: " + request.target().value()));
        switch (op) {
            case "REMOVE_FIELD" -> {
                Code fieldCode = new Code(Definitions.requiredText(diff, "fieldCode"));
                entities.save(entity.removeField(fieldCode, proposal -> true).entity());
            }
            case "ADD_REQUIRED_FIELD", "ADD_FIELD" -> {
                LogicalField field = Definitions.field(fieldDefinition(diff), entities);
                entities.save(entity.addField(field, proposal -> true).entity());
            }
            case "CHANGE_EXTENDS" -> {
                Code parentCode = Definitions.optionalCode(diff, "parentCode");
                entities.save(entity.withExtends(parentCode, entities, proposal -> true));
            }
            default -> throw new ValidationFailedException(
                    "Unsupported change request op: " + op, "op");
        }
    }

    private static Map<String, Object> fieldDefinition(Map<String, Object> diff) {
        Object field = diff.get("field");
        if (field == null) {
            throw new ValidationFailedException(
                    "Change request diff carries no field definition for " + diff.get("fieldCode"), "field");
        }
        return Definitions.asMap(field);
    }
}
