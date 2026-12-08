package cn.org.openbanking.dcc.infra.persistence;

import cn.org.openbanking.dcc.domain.model.ChangeRequestProposal;
import cn.org.openbanking.dcc.domain.model.ChangeRequestStore;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import cn.org.openbanking.dcc.infra.persistence.entity.ChangeRequestEntity;
import cn.org.openbanking.dcc.infra.persistence.repo.ChangeRequestJpaRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Persists pending breaking-change proposals; approved versions are still written elsewhere. */
@Repository
public class JpaChangeRequestStore implements ChangeRequestStore {

    private final ChangeRequestJpaRepository rows;
    private final TenantProvider tenants;
    private final ObjectMapper mapper = new ObjectMapper();

    public JpaChangeRequestStore(ChangeRequestJpaRepository rows, TenantProvider tenants) {
        this.rows = rows;
        this.tenants = tenants;
    }

    @Override
    @Transactional
    public UUID save(ChangeRequestProposal proposal, String message, Instant requestedAt) {
        Map<String, Object> diff = new LinkedHashMap<>(proposal.diff());
        diff.put("message", message);
        UUID id = UUID.randomUUID();
        rows.saveAndFlush(new ChangeRequestEntity(id, tenants.current().value(), "ENTITY",
                proposal.targetCode().value(), proposal.changeKind().name(), write(diff), proposal.status(), null,
                OffsetDateTime.ofInstant(requestedAt, ZoneOffset.UTC)));
        return id;
    }

    private String write(Map<String, Object> diff) {
        try {
            return mapper.writeValueAsString(diff);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot write change request diff", e);
        }
    }
}
