package cn.org.openbanking.dcc.generator.dialect;

import org.springframework.stereotype.Component;

/** TiDB speaks the MySQL dialect; only its identity changes. */
@Component
public final class TiDbDialect extends MySqlDialect {

    public TiDbDialect() {
        super("TIDB", "TiDB");
    }
}
