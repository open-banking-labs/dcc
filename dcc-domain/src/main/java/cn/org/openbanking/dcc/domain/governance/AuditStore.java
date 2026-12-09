package cn.org.openbanking.dcc.domain.governance;

/** Append-only audit trail port. */
public interface AuditStore {

    void append(AuditEntry entry);
}
