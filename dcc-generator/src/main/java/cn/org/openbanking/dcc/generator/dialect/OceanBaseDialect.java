package cn.org.openbanking.dcc.generator.dialect;

import org.springframework.stereotype.Component;

/** OceanBase in MySQL mode; only its identity changes. */
@Component
public final class OceanBaseDialect extends MySqlDialect {

    public OceanBaseDialect() {
        super("OCEANBASE", "OceanBase");
    }
}
