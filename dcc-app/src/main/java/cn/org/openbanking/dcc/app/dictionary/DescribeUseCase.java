package cn.org.openbanking.dcc.app.dictionary;

import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.app.kind.DescribeKindHandler;
import cn.org.openbanking.dcc.app.kind.HandlerRegistry;
import cn.org.openbanking.dcc.app.kind.KindRegistries;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.catalog.EnumValue;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Reads L1/L2 definitions; kind-specific projections live in {@link DescribeKindHandler}s. */
public class DescribeUseCase {

    public record Command(MetadataKind kind, String code, String version) {
    }

    public record DictionaryRef(String code, String dataType, boolean required, Integer length, Integer precision,
                                Integer scale, String pattern, List<EnumValue> enumValues, String sensitivity,
                                String status) {
    }

    public record FieldView(String code, String name, String dictionaryCode, String dataType, boolean required,
                            Integer length, Integer precision, Integer scale, String sensitivity, boolean identity,
                            String derivedExpression, DictionaryRef dictionary) {
    }

    public record Result(MetadataKind kind, String code, String name, String status, String version,
                         String description, List<String> aliases, String domainCode, String owner,
                         String sensitivity, List<FieldView> fields, List<DictionaryRef> references) {

        /** Old result shape without concept governance fields. */
        public Result(MetadataKind kind, String code, String name, String status, String version,
                      String description, List<String> aliases, List<FieldView> fields,
                      List<DictionaryRef> references) {
            this(kind, code, name, status, version, description, aliases, null, null, null, fields, references);
        }
    }

    private final HandlerRegistry<DescribeKindHandler> handlers;

    public DescribeUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities) {
        this(KindRegistries.of(concepts, dictionaries, entities, null, null, null, null, null, null, null)
                .describe());
    }

    public DescribeUseCase(HandlerRegistry<DescribeKindHandler> handlers) {
        this.handlers = handlers;
    }

    @Transactional(readOnly = true)
    public Result execute(Command command) {
        if (command.kind() == null) {
            throw new ValidationFailedException("kind is required", "kind");
        }
        if (command.code() == null || command.code().isBlank()) {
            throw new ValidationFailedException("code is required", "code");
        }
        return handlers.require(command.kind()).describe(command);
    }
}
