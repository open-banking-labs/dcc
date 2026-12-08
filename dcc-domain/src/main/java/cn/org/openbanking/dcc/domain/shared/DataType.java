package cn.org.openbanking.dcc.domain.shared;

/** Types allowed for a DictionaryItem or an inline LogicalField. */
public enum DataType {
    STRING,
    INTEGER,
    LONG,
    DECIMAL,
    BOOLEAN,
    DATE,
    DATETIME,
    ENUM,
    UUID,
    JSON
}
