package cn.org.openbanking.dcc.adapter.web;

import cn.org.openbanking.dcc.app.governance.ChangeRequestUseCase;
import cn.org.openbanking.dcc.app.governance.QualityRuleUseCase;
import cn.org.openbanking.dcc.client.ChangeRequestResponse;
import cn.org.openbanking.dcc.client.DecisionRequest;
import cn.org.openbanking.dcc.client.QualityRuleRequest;
import cn.org.openbanking.dcc.client.QualityRuleResponse;
import cn.org.openbanking.dcc.domain.governance.ChangeRequest;
import cn.org.openbanking.dcc.domain.governance.ChangeRequestStatus;
import cn.org.openbanking.dcc.domain.governance.QualityRule;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(ApiPaths.V1)
public class GovernanceController {

    private final QualityRuleUseCase rules;
    private final ChangeRequestUseCase changes;

    public GovernanceController(QualityRuleUseCase rules, ChangeRequestUseCase changes) {
        this.rules = rules;
        this.changes = changes;
    }

    @GetMapping("/quality-rules")
    public List<QualityRuleResponse> listRules() {
        return rules.list().stream().map(GovernanceController::toResponse).toList();
    }

    @PostMapping("/quality-rules")
    public ResponseEntity<QualityRuleResponse> createRule(@RequestBody QualityRuleRequest request) {
        QualityRule rule = rules.create(request.code(), request.scope(), request.target(), request.type(),
                request.severity(), request.params());
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(rule));
    }

    @DeleteMapping("/quality-rules/{id}")
    public ResponseEntity<Void> deleteRule(@PathVariable UUID id) {
        return rules.delete(id) ? ResponseEntity.noContent().build() : ResponseEntity.notFound().build();
    }

    @GetMapping("/change-requests")
    public List<ChangeRequestResponse> listChanges(@RequestParam(required = false) String status) {
        ChangeRequestStatus filter = status == null || status.isBlank() ? null
                : ChangeRequestStatus.valueOf(status);
        return changes.list(filter).stream().map(GovernanceController::toResponse).toList();
    }

    @PostMapping("/change-requests/{id}/approve")
    public ChangeRequestResponse approve(@PathVariable UUID id, @RequestBody DecisionRequest request,
                                         Authentication authentication) {
        return toResponse(changes.approve(id, actor(authentication), request.note()));
    }

    @PostMapping("/change-requests/{id}/reject")
    public ChangeRequestResponse reject(@PathVariable UUID id, @RequestBody DecisionRequest request,
                                        Authentication authentication) {
        return toResponse(changes.reject(id, actor(authentication), request.note()));
    }

    /** The caller's identity comes from the security context, never from the request body. */
    private static String actor(Authentication authentication) {
        if (authentication == null || authentication instanceof AnonymousAuthenticationToken) {
            return "dev";
        }
        return authentication.getName();
    }

    private static QualityRuleResponse toResponse(QualityRule rule) {
        return new QualityRuleResponse(rule.id(), rule.code().value(), rule.scope().name(),
                rule.target().value(), rule.type().name(), rule.severity().name(), rule.expression());
    }

    private static ChangeRequestResponse toResponse(ChangeRequest request) {
        return new ChangeRequestResponse(request.id(), request.target().value(), request.targetType(),
                request.changeKind(), request.status().name(), request.diffSummary(), request.requestedBy(),
                request.decidedBy());
    }
}
