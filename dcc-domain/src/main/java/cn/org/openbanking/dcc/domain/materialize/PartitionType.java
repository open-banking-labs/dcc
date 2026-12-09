package cn.org.openbanking.dcc.domain.materialize;

/** The logical type of native partitioning, stored verbatim in L3 snapshots. */
public enum PartitionType {
    HASH,
    RANGE,
    LIST
}
