package cn.org.openbanking.dcc.app.export;

import cn.org.openbanking.dcc.domain.ddl.DdlScript;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.export.ExportScope;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;

import java.util.List;

/**
 * One immutable snapshot of everything an export handler may need. Slots that a given type does not
 * use (for example table artifacts for a dictionary export) are normalised to empty lists.
 */
public record ExportSource(ExportScope scope, List<String> applications, List<DictionaryRow> dictionaries,
                           List<EntityView> entities, List<ApiArtifact> apiMaterializations,
                           List<TableArtifact> tableArtifacts, List<DdlScript> ddlScripts, boolean baseline) {

    public record DictionaryRow(String group, DictionaryItem item, int references) {
    }

    public record EntityView(LogicalEntity entity, List<DictionaryItem> dictionaries) {
    }

    public record ApiArtifact(Materialization materialization, LogicalEntity entity,
                              List<DictionaryItem> dictionaries) {
    }

    public record TableArtifact(Materialization materialization, LogicalEntity entity,
                                List<DictionaryItem> dictionaries) {
    }

    public ExportSource {
        dictionaries = dictionaries == null ? List.of() : List.copyOf(dictionaries);
        applications = applications == null ? List.of() : List.copyOf(applications);
        entities = entities == null ? List.of() : List.copyOf(entities);
        apiMaterializations = apiMaterializations == null ? List.of() : List.copyOf(apiMaterializations);
        tableArtifacts = tableArtifacts == null ? List.of() : List.copyOf(tableArtifacts);
        ddlScripts = ddlScripts == null ? List.of() : List.copyOf(ddlScripts);
    }

    public ExportSource(ExportScope scope, List<String> applications, List<DictionaryRow> dictionaries,
                        List<EntityView> entities, List<ApiArtifact> apiMaterializations,
                        List<TableArtifact> tableArtifacts, List<DdlScript> ddlScripts) {
        this(scope, applications, dictionaries, entities, apiMaterializations, tableArtifacts, ddlScripts, false);
    }

    public static ExportSource of(ExportScope scope) {
        return new ExportSource(scope, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), false);
    }
}
