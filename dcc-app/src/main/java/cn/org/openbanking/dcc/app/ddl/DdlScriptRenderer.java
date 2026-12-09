package cn.org.openbanking.dcc.app.ddl;

import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;

/** Rendering port implemented by dcc-generator; the app layer never depends on templates or dialects. */
public interface DdlScriptRenderer {

    /**
     * A rendered script; {@code requiresReview} marks plans that contain comments instead of
     * executable DDL and must be checked by a human before running.
     */
    record Rendered(String script, String description, boolean requiresReview) {

        public Rendered(String script, String description) {
            this(script, description, false);
        }
    }

    Rendered renderCreate(LogicalEntity entity, Materialization materialization, String dialectCode);

    Rendered renderAlter(LogicalEntity from, Materialization previous, LogicalEntity to,
                         Materialization next, String dialectCode);
}
