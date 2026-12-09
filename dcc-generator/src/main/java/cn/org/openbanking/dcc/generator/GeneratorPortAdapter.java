package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.app.GeneratedArtifact;
import cn.org.openbanking.dcc.app.GeneratorPort;
import cn.org.openbanking.dcc.app.TargetFormat;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import org.springframework.stereotype.Component;

import java.util.List;

/** Renders the app-owned generation command with the generator's deterministic templates. */
@Component
public class GeneratorPortAdapter implements GeneratorPort {

    private final ArtifactGenerator generator;

    public GeneratorPortAdapter(ArtifactGenerator generator) {
        this.generator = generator;
    }

    @Override
    public List<GeneratedArtifact> generate(LogicalEntity entity, Materialization materialization,
                                            List<DictionaryItem> dictionaries, TargetFormat format) {
        GenerationInput input = new GenerationInput(entity, materialization, dictionaries);
        GeneratedFile file = generator.generate(input, Format.valueOf(format.name()));
        return List.of(new GeneratedArtifact(file.name(), file.mediaType(), file.content(), file.sha256()));
    }
}
