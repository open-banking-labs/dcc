package cn.org.openbanking.dcc.app.generate;

import cn.org.openbanking.dcc.app.GeneratedArtifact;
import cn.org.openbanking.dcc.app.GeneratorPort;
import cn.org.openbanking.dcc.app.TargetFormat;
import cn.org.openbanking.dcc.domain.catalog.DictionaryCatalog;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.MaterializationStore;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Loads one frozen L2 version plus its L3 projection and asks the generator port to render it. */
public class GenerateUseCase {

    public record Command(String entityCode, String entityVersion, String applicationCode, String targetKind,
                          String targetName, String format) {
    }

    public record Result(String modelRef, List<GeneratedArtifact> files) {
    }

    private final EntityRepository entities;
    private final DictionaryCatalog dictionaries;
    private final MaterializationStore materializations;
    private final GeneratorPort generator;

    public GenerateUseCase(EntityRepository entities, DictionaryCatalog dictionaries,
                           MaterializationStore materializations, GeneratorPort generator) {
        this.entities = entities;
        this.dictionaries = dictionaries;
        this.materializations = materializations;
        this.generator = generator;
    }

    @Transactional(readOnly = true)
    public Result execute(Command command) {
        String entityCode = require(command.entityCode(), "entityCode");
        String entityVersion = require(command.entityVersion(), "entityVersion");
        String applicationCode = require(command.applicationCode(), "applicationCode");
        String targetName = require(command.targetName(), "targetName");
        TargetKind kind = parse(TargetKind.class, command.targetKind(), "targetKind");
        TargetFormat format = parse(TargetFormat.class, command.format(), "format");

        LogicalEntity entity = entities.find(new Code(entityCode), SemVer.parse(entityVersion))
                .orElseThrow(() -> new NotFoundException("Entity version not found: " + entityCode + "@" + entityVersion));
        Materialization materialization = materializations.findByApplication(new Code(applicationCode)).stream()
                .filter(item -> item.targetKind() == kind && item.targetName().equals(targetName))
                .filter(item -> item.entityCode().value().equals(entityCode)
                        && item.entityVersion().equals(entity.version()))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Materialization not found: " + applicationCode + "."
                        + targetName));

        List<DictionaryItem> items = new ArrayList<>();
        for (var field : entity.fields()) {
            if (field.dictionaryCode() != null) {
                dictionaries.findByCode(field.dictionaryCode())
                        .ifPresent(items::add);
            }
        }
        return new Result(entity.code().value() + "@sha256:" + entity.contentHash(),
                generator.generate(entity, materialization, items, format));
    }

    private static <T extends Enum<T>> T parse(Class<T> type, String value, String path) {
        if (value == null || value.isBlank()) {
            throw new ValidationFailedException(path + " is required", path);
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException error) {
            throw new ValidationFailedException(path + " is invalid: " + value, path);
        }
    }

    private static String require(String value, String path) {
        if (value == null || value.isBlank()) {
            throw new ValidationFailedException(path + " is required", path);
        }
        return value.trim();
    }
}
