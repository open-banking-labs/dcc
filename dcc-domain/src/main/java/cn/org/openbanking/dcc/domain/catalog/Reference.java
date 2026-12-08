package cn.org.openbanking.dcc.domain.catalog;

/** A single incoming reference, returned in structured error details. */
public record Reference(ReferenceKind kind, String code, String field) {
}
