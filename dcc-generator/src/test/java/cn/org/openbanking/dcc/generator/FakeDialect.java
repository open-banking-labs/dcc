package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.export.SqlDialect;
import cn.org.openbanking.dcc.domain.shared.DataType;

/** Test-only SPI implementation; nothing in the core modules knows about it. */
public final class FakeDialect implements SqlDialect {

    @Override
    public String code() {
        return "FAKE";
    }

    @Override
    public String displayName() {
        return "Fake SQL";
    }

    @Override
    public String quote(String identifier) {
        return "[" + identifier + "]";
    }

    @Override
    public String columnType(DataType type, Integer length, Integer precision, Integer scale) {
        return "fake_" + (type == null ? "string" : type.name().toLowerCase(java.util.Locale.ROOT));
    }

    @Override
    public String tableSuffix(String schema, String table) {
        return "ENGINE=FAKE";
    }
}
