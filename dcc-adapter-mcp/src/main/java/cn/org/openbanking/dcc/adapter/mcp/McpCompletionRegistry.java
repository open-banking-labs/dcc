package cn.org.openbanking.dcc.adapter.mcp;

import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.materialize.MaterializationStore;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import io.modelcontextprotocol.server.McpServerFeatures.SyncCompletionSpecification;
import io.modelcontextprotocol.spec.McpSchema.CompleteReference;
import io.modelcontextprotocol.spec.McpSchema.CompleteRequest;
import io.modelcontextprotocol.spec.McpSchema.CompleteResult;
import io.modelcontextprotocol.spec.McpSchema.CompleteResult.CompleteCompletion;
import io.modelcontextprotocol.spec.McpSchema.PromptReference;
import io.modelcontextprotocol.spec.McpSchema.ResourceReference;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.stream.Stream;

/**
 * Publishes MCP {@code completion/complete} candidates for the DCC prompts and resource templates.
 *
 * <p>The SDK models completion as one {@link SyncCompletionSpecification} per {@link CompleteReference}
 * (prompt name or resource URI template); Spring AI 2.1 collects a {@code List} of them from the
 * application context, exactly like resource templates and prompts. There is no
 * {@code McpSyncServer#addCompletion} in mcp-core 2.2.0, so {@link #dccCompletionSpecifications()}
 * is the programmatic entry point.
 *
 * <p>Candidates come from the same tenant-scoped ports as the REST/MCP read models:
 * concepts, dictionaries and entities for {@code code}, dictionary first segments for
 * {@code group}, and materialization application codes for {@code application}.
 */
@Component
public final class McpCompletionRegistry {

    /** Contract cap for one completion response. */
    static final int MAX_CANDIDATES = 100;

    private final ConceptRepository concepts;
    private final DictionaryRepository dictionaries;
    private final EntityRepository entities;
    private final MaterializationStore materializations;
    private final List<SyncCompletionSpecification> specifications;

    public McpCompletionRegistry(McpPromptRegistry prompts, McpResourceRegistry resources,
                                 ConceptRepository concepts, DictionaryRepository dictionaries,
                                 EntityRepository entities, MaterializationStore materializations) {
        this.concepts = concepts;
        this.dictionaries = dictionaries;
        this.entities = entities;
        this.materializations = materializations;
        this.specifications = build(prompts, resources);
    }

    /** Completion specifications in registration order; used by tests. */
    public List<SyncCompletionSpecification> specifications() {
        return specifications;
    }

    /** Spring AI 2.1 collects these beans into the MCP server's completion list. */
    @Bean
    public List<SyncCompletionSpecification> dccCompletionSpecifications() {
        return specifications;
    }

    private List<SyncCompletionSpecification> build(McpPromptRegistry prompts, McpResourceRegistry resources) {
        List<CompletionSpec> specs = new ArrayList<>();
        for (DccPrompt prompt : prompts.prompts()) {
            specs.add(new CompletionSpec(new PromptReference(prompt.name()),
                    (argument, value) -> promptCandidates(argument)));
        }
        for (DccResource resource : resources.resources()) {
            specs.add(new CompletionSpec(new ResourceReference(resource.uriTemplate()),
                    (argument, value) -> resourceCandidates(resource.name(), argument)));
        }

        Set<String> keys = new LinkedHashSet<>();
        List<SyncCompletionSpecification> result = new ArrayList<>(specs.size());
        for (CompletionSpec spec : specs) {
            if (!keys.add(spec.key())) {
                throw new IllegalStateException("Duplicate MCP completion reference: " + spec.key());
            }
            result.add(new SyncCompletionSpecification(spec.reference(),
                    (exchange, request) -> complete(request, spec.candidates())));
        }
        return List.copyOf(result);
    }

    private static CompleteResult complete(CompleteRequest request,
                                           BiFunction<String, String, List<String>> candidates) {
        String name = request.argument() == null ? null : request.argument().name();
        String value = request.argument() == null ? "" : request.argument().value();
        return complete(value, candidates.apply(name, value));
    }

    /** Prefix filter, dedupe, code order, then the 100-candidate cap; no match is an empty list. */
    static CompleteResult complete(String prefix, List<String> candidates) {
        String needle = prefix == null ? "" : prefix.trim().toLowerCase(Locale.ROOT);
        List<String> matched = candidates.stream()
                .filter(Objects::nonNull)
                .filter(candidate -> candidate.toLowerCase(Locale.ROOT).startsWith(needle))
                .distinct()
                .sorted()
                .toList();
        List<String> values = matched.size() <= MAX_CANDIDATES
                ? matched : matched.subList(0, MAX_CANDIDATES);
        return new CompleteResult(new CompleteCompletion(List.copyOf(values), matched.size(),
                matched.size() > MAX_CANDIDATES));
    }

    private List<String> promptCandidates(String argument) {
        if (argument == null) {
            return List.of();
        }
        return switch (argument) {
            case "entityCode" -> entityCodes();
            case "applicationCode" -> applications();
            default -> List.of();
        };
    }

    private List<String> resourceCandidates(String resourceName, String argument) {
        if (argument == null) {
            return List.of();
        }
        return switch (resourceName) {
            case "concept" -> "code".equals(argument) ? conceptCodes() : List.of();
            case "dictionary" -> "code".equals(argument) ? dictionaryCodes() : List.of();
            case "dictionary-group" -> "group".equals(argument) ? dictionaryGroups() : List.of();
            case "entity", "entity-fields" -> "code".equals(argument) ? entityCodes() : List.of();
            case "table", "api" -> "application".equals(argument) ? applications() : List.of();
            default -> List.of();
        };
    }

    private List<String> conceptCodes() {
        return codes(concepts.search("", Integer.MAX_VALUE).stream().map(concept -> concept.code().value()));
    }

    private List<String> dictionaryCodes() {
        return codes(dictionaries.search("", Integer.MAX_VALUE).stream().map(item -> item.code().value()));
    }

    private List<String> dictionaryGroups() {
        return codes(dictionaryCodes().stream().map(McpResourceRegistry::groupOf));
    }

    private List<String> entityCodes() {
        return codes(entities.search("", Integer.MAX_VALUE).stream().map(entity -> entity.code().value()));
    }

    private List<String> applications() {
        return codes(materializations.findAll().stream().map(row -> row.applicationCode().value()));
    }

    private static List<String> codes(Stream<String> values) {
        return values.filter(Objects::nonNull).distinct().sorted().toList();
    }

    private record CompletionSpec(CompleteReference reference,
                                  BiFunction<String, String, List<String>> candidates) {

        String key() {
            return reference.type() + ":" + reference.identifier();
        }
    }
}
