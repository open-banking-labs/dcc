package cn.org.openbanking.dcc.app.governance;

import cn.org.openbanking.dcc.domain.governance.AuditLog;
import cn.org.openbanking.dcc.domain.governance.ChangeRequest;
import cn.org.openbanking.dcc.domain.governance.ChangeRequestRepository;
import cn.org.openbanking.dcc.domain.governance.ChangeRequestStatus;
import cn.org.openbanking.dcc.domain.governance.DecisionPayload;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.VersionDecision;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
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

    private void applyDiff(ChangeRequest request) {
        Object op = request.diff().get("op");
        if (!"REMOVE_FIELD".equals(op)) {
            return;
        }
        Code fieldCode = new Code(String.valueOf(request.diff().get("fieldCode")));
        LogicalEntity entity = entities.findCurrent(request.target())
                .orElseThrow(() -> new NotFoundException("Entity not found: " + request.target().value()));
        VersionDecision decision = entity.removeField(fieldCode, proposal -> true);
        entities.save(decision.entity());
    }
}
