package cn.org.openbanking.dcc.domain.export;

/** Lifecycle of an asynchronous export job. */
public enum ExportStatus {
    PENDING,
    RUNNING,
    SUCCEEDED,
    FAILED
}
