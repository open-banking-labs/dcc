package cn.org.openbanking.dcc.app;

import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;

import java.util.List;

/** Outbound port implemented by dcc-generator; keeps the use case independent of rendering details. */
public interface GeneratorPort {

    List<GeneratedArtifact> generate(LogicalEntity entity, Materialization materialization,
                                     List<DictionaryItem> dictionaries, TargetFormat format);
}
