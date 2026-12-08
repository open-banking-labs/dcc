package cn.org.openbanking.dcc.app.impact;

import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.catalog.Reference;
import cn.org.openbanking.dcc.domain.catalog.ReferenceCounter;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/** Reads the real reference projection so an Agent can see who a change would affect. */
public class ImpactUseCase {

    public record Command(MetadataKind kind, String code, String change) {
    }

    public record Impact(String kind, String code, String field, String reason, String severity) {
    }

    public record Result(int total, List<Impact> impacts) {
    }

    private final ConceptRepository concepts;
    private final DictionaryRepository dictionaries;
    private final EntityRepository entities;
    private final ReferenceCounter references;

    public ImpactUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities,
                         ReferenceCounter references) {
        this.concepts = concepts;
        this.dictionaries = dictionaries;
        this.entities = entities;
        this.references = references;
    }

    @Transactional(readOnly = true)
    public Result execute(Command command) {
        if (command.kind() == null) {
            throw new ValidationFailedException("kind is required", "kind");
        }
        if (command.code() == null || command.code().isBlank()) {
            throw new ValidationFailedException("code is required", "code");
        }
        Code code = new Code(command.code().trim());
        List<Reference> found = switch (command.kind()) {
            case CONCEPT -> {
                if (concepts.findByCode(code).isEmpty()) {
                    throw new NotFoundException("Concept not found: " + code.value());
                }
                yield concepts.referencesOf(code);
            }
            case DICTIONARY -> {
                if (dictionaries.findByCode(code).isEmpty()) {
                    throw new NotFoundException("Dictionary not found: " + code.value());
                }
                yield dictionaries.referencesOf(code);
            }
            case ENTITY -> {
                if (entities.findCurrent(code).isEmpty()) {
                    throw new NotFoundException("Entity not found: " + code.value());
                }
                yield references.to(code);
            }
        };
        String severity = breaking(command.change()) ? "BREAKING" : "INFO";
        List<Impact> impacts = found.stream()
                .map(item -> new Impact(item.kind().name(), item.code(), item.field(), "references", severity))
                .toList();
        return new Result(impacts.size(), impacts);
    }

    private static boolean breaking(String change) {
        if (change == null) {
            return true;
        }
        return switch (change.trim().toUpperCase(Locale.ROOT)) {
            case "DEPRECATE", "DELETE", "REMOVE", "RENAME" -> true;
            default -> false;
        };
    }
}
