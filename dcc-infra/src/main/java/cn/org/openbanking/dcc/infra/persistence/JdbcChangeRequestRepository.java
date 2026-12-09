package cn.org.openbanking.dcc.infra.persistence;

import cn.org.openbanking.dcc.domain.governance.ChangeRequest;
import cn.org.openbanking.dcc.domain.governance.ChangeRequestRepository;
import cn.org.openbanking.dcc.domain.governance.ChangeRequestStatus;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcChangeRequestRepository implements ChangeRequestRepository {

    private final JdbcTemplate jdbc;
    private final TenantProvider tenants;
    private final ObjectMapper mapper = new ObjectMapper();

    public JdbcChangeRequestRepository(JdbcTemplate jdbc, TenantProvider tenants) {
        this.jdbc = jdbc;
        this.tenants = tenants;
    }

    @Override
    public ChangeRequest save(ChangeRequest request) {
        jdbc.update("update change_request set status = ?, decided_by = ?, decided_at = ?, decision_note = ? "
                        + "where tenant_id = ? and id = ?",
                request.status().name(), request.decidedBy(), timestamp(request.decidedAt()),
                request.decisionNote(), tenants.current().value(), request.id());
        return request;
    }

    @Override
    public Optional<ChangeRequest> findById(UUID id) {
        return jdbc.query("select * from change_request where tenant_id = ? and id = ?", mapper(),
                tenants.current().value(), id).stream().findFirst();
    }

    @Override
    public List<ChangeRequest> findByStatus(ChangeRequestStatus status) {
        return jdbc.query("select * from change_request where tenant_id = ? and status = ? order by created_at desc",
                mapper(), tenants.current().value(), status.name());
    }

    @Override
    public List<ChangeRequest> findAll() {
        return jdbc.query("select * from change_request where tenant_id = ? order by created_at desc",
                mapper(), tenants.current().value());
    }

    private RowMapper<ChangeRequest> mapper() {
        return (rs, rowNum) -> ChangeRequest.restore(rs.getObject("id", UUID.class),
                new Code(rs.getString("target_code")), rs.getString("target_type"), rs.getString("change_kind"),
                read(rs.getString("diff")), ChangeRequestStatus.valueOf(rs.getString("status")),
                rs.getString("requested_by"), instant(rs.getTimestamp("created_at")),
                rs.getString("decided_by"), instant(rs.getTimestamp("decided_at")),
                rs.getString("decision_note"));
    }

    private Map<String, Object> read(String json) {
        try {
            return mapper.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception e) {
            throw new IllegalStateException("cannot parse change request diff", e);
        }
    }

    private static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static Instant instant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
