package cn.org.openbanking.dcc.domain.governance;

public interface AuditLog {

    void record(String actor, String action, String targetType, String targetCode, String detail);
}
