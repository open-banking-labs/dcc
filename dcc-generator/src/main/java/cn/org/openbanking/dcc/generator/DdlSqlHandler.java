package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.app.export.ExportHandler;
import cn.org.openbanking.dcc.app.export.ExportSource;
import cn.org.openbanking.dcc.app.export.RenderedExport;
import cn.org.openbanking.dcc.domain.export.DialectRegistry;
import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportType;
import cn.org.openbanking.dcc.domain.export.SqlDialect;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import org.springframework.stereotype.Component;

/** Built-in DDL bundle; the dialect is resolved from the stored job code, not from an enum switch. */
@Component
public final class DdlSqlHandler implements ExportHandler {

    private final DialectRegistry dialects;
    private final ArtifactGenerator generator;

    public DdlSqlHandler(DialectRegistry dialects, ArtifactGenerator generator) {
        this.dialects = dialects;
        this.generator = generator;
    }

    @Override
    public ExportType type() {
        return ExportType.DDL;
    }

    @Override
    public ExportFormat format() {
        return ExportFormat.SQL;
    }

    @Override
    public String description() {
        return "导出为迁移历史（按 scriptVersion 顺序执行）；baseline=true 附带 V000 全量";
    }

    @Override
    public boolean baselineSupported() {
        return true;
    }

    @Override
    public RenderedExport render(ExportSource source, String dialectCode) {
        SqlDialect dialect = dialects.require(dialectCode);
        if (source.baseline() || !source.ddlScripts().isEmpty()) {
            return DdlZip.render(source, source.ddlScripts(),
                    source.baseline() ? renderFullCreate(source, dialect) : null);
        }
        return ExportViews.text("ddl.sql", renderFullCreate(source, dialect));
    }

    private String renderFullCreate(ExportSource source, SqlDialect dialect) {
        StringBuilder sql = new StringBuilder("-- DCC DDL export (" + dialect.code() + ")\n")
                .append("-- 范围：").append(source.scope().description()).append('\n');
        for (ExportSource.TableArtifact artifact : source.tableArtifacts()) {
            LogicalEntity entity = artifact.entity();
            sql.append("-- model@sha256:").append(entity.code().value()).append('@')
                    .append(entity.contentHash()).append('\n');
            GenerationInput input = new GenerationInput(entity, artifact.materialization(), artifact.dictionaries());
            for (String statement : PlacementDdl.create(generator, input, dialect)) {
                sql.append(statement).append('\n');
            }
        }
        return sql.toString();
    }
}
