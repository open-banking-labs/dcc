package cn.org.openbanking.dcc.adapter.mcp;

import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.app.dictionary.DescribeUseCase;
import cn.org.openbanking.dcc.app.list.ListUseCase;
import cn.org.openbanking.dcc.client.DescribeResponse;
import cn.org.openbanking.dcc.domain.artifact.Artifact;
import cn.org.openbanking.dcc.domain.artifact.ArtifactStore;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.materialize.FieldMapping;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.MaterializationStore;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import io.modelcontextprotocol.server.McpServerFeatures.SyncResourceTemplateSpecification;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpSchema.ReadResourceResult;
import io.modelcontextprotocol.spec.McpSchema.ResourceTemplate;
import io.modelcontextprotocol.spec.McpSchema.TextResourceContents;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Publishes every DCC metadata resource as one MCP Resource Template.
 *
 * <p>The contract uses parameterized URIs ({@code meta://entity/{code}@{version}}), so the server
 * exposes them through {@code resources/templates/list}; {@code resources/read} is handled by the
 * matching reader below. All reads reuse {@link DescribeUseCase}, {@link ListUseCase},
 * {@link MaterializationStore} and {@link ArtifactStore}.
 */
@Component
public final class McpResourceRegistry {

    /** Contract budget for one resource body, see docs/constitution.md §10. */
    static final int MAX_CONTENT_BYTES = 32 * 1024;
    private static final String MIME = "application/json";
    private static final String TRUNCATION_HINT =
            "内容超过 32KB，已截断。请改用更细粒度的子资源 URI（如 meta://entity/{code}/fields）"
                    + "或 tools/describe 获取完整定义。";

    private static final Pattern CONCEPT = Pattern.compile("^meta://concept/([^/]+)$");
    private static final Pattern DICTIONARY = Pattern.compile("^meta://dictionary/([^/]+)$");
    private static final Pattern ENTITY_VERSION = Pattern.compile("^meta://entity/([^/@]+)@([^/]+)$");
    private static final Pattern ENTITY_FIELDS = Pattern.compile("^meta://entity/([^/]+)/fields$");
    private static final Pattern TABLE = Pattern.compile("^meta://table/([^/]+)/([^/]+)$");
    private static final Pattern API = Pattern.compile("^meta://api/([^/]+)/([^/]+)$");

    private final DescribeUseCase describe;
    private final ListUseCase list;
    private final DictionaryRepository dictionaries;
    private final MaterializationStore materializations;
    private final ArtifactStore artifacts;
    private final McpProtocolMapper mapper;
    private final JsonMapper json;
    private final List<DccResource> resources;

    public McpResourceRegistry(DescribeUseCase describe, ListUseCase list, DictionaryRepository dictionaries,
                               MaterializationStore materializations, ArtifactStore artifacts,
                               McpProtocolMapper mapper, JsonMapper json) {
        this.describe = describe;
        this.list = list;
        this.dictionaries = dictionaries;
        this.materializations = materializations;
        this.artifacts = artifacts;
        this.mapper = mapper;
        this.json = json;
        this.resources = List.of(
                        new DccResource("meta://concept/{code}", "concept", "概念",
                                "概念本体、别名与真实引用计数。", this::concept),
                        new DccResource("meta://dictionary/{code}", "dictionary", "字典项",
                                "字典项完整定义：类型、长度、精度、模式、枚举与敏感级别。",
                                this::dictionaryOrGroup),
                        new DccResource("meta://dictionary/{group}", "dictionary-group", "字典分组",
                                "同一分组（code 首个点之前的部分）的字典项摘要列表，按 code 排序。",
                                this::dictionaryOrGroup),
                        new DccResource("meta://entity/{code}@{version}", "entity", "实体版本",
                                "实体完整定义；字段内联所引用字典项的 dataType 与约束。", this::entity),
                        new DccResource("meta://entity/{code}/fields", "entity-fields", "实体字段",
                                "实体当前版本的字段列表；字段内联所引用字典项。", this::entityFields),
                        new DccResource("meta://table/{application}/{name}", "table", "载体表",
                                "物化后的表结构、字段映射、省略字段与 artifact 指纹。", this::table),
                        new DccResource("meta://api/{application}/{code}", "api", "载体接口",
                                "物化后的接口结构、字段映射、省略字段与 artifact 指纹。", this::api))
                .stream()
                .sorted(Comparator.comparing(DccResource::uriTemplate))
                .toList();
    }

    /** Registered resources in URI-template order; used by tests. */
    public List<DccResource> resources() {
        return resources;
    }

    /** Spring AI 2.1 collects these beans into the MCP server's resource-template list. */
    @Bean
    public List<SyncResourceTemplateSpecification> dccResourceTemplateSpecifications() {
        return resources.stream().map(this::specification).toList();
    }

    private SyncResourceTemplateSpecification specification(DccResource resource) {
        ResourceTemplate template = ResourceTemplate.builder(resource.uriTemplate(), resource.name())
                .title(resource.title())
                .description(resource.description())
                .mimeType(MIME)
                .build();
        return new SyncResourceTemplateSpecification(template, (exchange, request) ->
                new ReadResourceResult(List.of(TextResourceContents.builder(request.uri(),
                                read(resource, request.uri()))
                        .mimeType(MIME)
                        .build())));
    }

    private String read(DccResource resource, String uri) {
        try {
            return fit(json, uri, resource.reader().apply(uri));
        } catch (McpError error) {
            throw error;
        } catch (NotFoundException error) {
            throw notFound(error.getMessage(), uri);
        } catch (DomainException error) {
            throw invalid(error.getMessage(), uri);
        }
    }

    private String concept(String uri) {
        String code = capture(uri, CONCEPT, "meta://concept/{code}")[0];
        DescribeUseCase.Result result = describe.execute(
                new DescribeUseCase.Command(MetadataKind.CONCEPT, code, null));
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("kind", result.kind().name());
        view.put("code", result.code());
        view.put("name", result.name());
        view.put("status", result.status());
        view.put("description", result.description());
        view.put("aliases", result.aliases());
        view.put("domainCode", result.domainCode());
        view.put("owner", result.owner());
        view.put("sensitivity", result.sensitivity());
        view.put("usageCount", usage(list.concepts(code, ListUseCase.MAX_LIMIT), code));
        return json.writeValueAsString(view);
    }

    private String dictionary(String uri) {
        String code = capture(uri, DICTIONARY, "meta://dictionary/{code}")[0];
        DescribeUseCase.Result result = describe.execute(
                new DescribeUseCase.Command(MetadataKind.DICTIONARY, code, null));
        DescribeUseCase.DictionaryRef ref = result.references().stream().findFirst().orElse(null);
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("kind", result.kind().name());
        view.put("code", result.code());
        view.put("name", result.name());
        view.put("status", result.status());
        if (ref != null) {
            view.put("dataType", ref.dataType());
            view.put("required", ref.required());
            view.put("length", ref.length());
            view.put("precision", ref.precision());
            view.put("scale", ref.scale());
            view.put("pattern", ref.pattern());
            view.put("enumValues", ref.enumValues());
            view.put("sensitivity", ref.sensitivity());
        }
        view.put("usageCount", usage(list.dictionaries(code, ListUseCase.MAX_LIMIT), code));
        return json.writeValueAsString(view);
    }

    /**
     * Both {@code meta://dictionary/{code}} and {@code meta://dictionary/{group}} share one URI
     * shape, so the concrete value decides: an exact code wins, otherwise the value is a group.
     */
    private String dictionaryOrGroup(String uri) {
        String value = capture(uri, DICTIONARY, "meta://dictionary/{code}")[0];
        if (dictionaries.findByCode(new Code(value)).isPresent()) {
            return dictionary(uri);
        }
        return dictionaryGroup(value);
    }

    private String dictionaryGroup(String group) {
        List<DictionaryItem> items = itemsOfGroup(group, dictionaries.search("", Integer.MAX_VALUE));
        if (items.isEmpty()) {
            throw new NotFoundException("Dictionary group not found: " + group);
        }
        return json.writeValueAsString(groupView(group, items));
    }

    /** A dictionary group is the part of the code before its first dot; a dotless code is its own group. */
    static String groupOf(String code) {
        int dot = code.indexOf('.');
        return dot < 0 ? code : code.substring(0, dot);
    }

    static List<DictionaryItem> itemsOfGroup(String group, List<DictionaryItem> items) {
        return items.stream()
                .filter(item -> groupOf(item.code().value()).equals(group))
                .sorted(Comparator.comparing(item -> item.code().value()))
                .toList();
    }

    /** Group payload from the contract; an empty item list stays a valid {@code {group, items:[]}} body. */
    static Map<String, Object> groupView(String group, List<DictionaryItem> items) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("group", group);
        view.put("items", items.stream().map(McpResourceRegistry::dictionaryItem).toList());
        return view;
    }

    private static Map<String, Object> dictionaryItem(DictionaryItem item) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("code", item.code().value());
        view.put("name", item.name());
        view.put("dataType", item.dataType().name());
        view.put("length", item.length());
        view.put("precision", item.precision());
        view.put("scale", item.scale());
        view.put("required", item.required());
        view.put("pattern", item.pattern());
        view.put("enumValues", item.enumValues().stream()
                .map(value -> Map.of("code", value.code(), "label", value.label()))
                .toList());
        view.put("sensitivity", item.sensitivity().name());
        view.put("status", item.status().name());
        return view;
    }

    private String entity(String uri) {
        String[] parts = capture(uri, ENTITY_VERSION, "meta://entity/{code}@{version}");
        DescribeUseCase.Result result = describe.execute(
                new DescribeUseCase.Command(MetadataKind.ENTITY, parts[0], parts[1]));
        return json.writeValueAsString(mapper.describe(result));
    }

    private String entityFields(String uri) {
        String code = capture(uri, ENTITY_FIELDS, "meta://entity/{code}/fields")[0];
        DescribeResponse entity = mapper.describe(describe.execute(
                new DescribeUseCase.Command(MetadataKind.ENTITY, code, null)));
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("kind", entity.kind());
        view.put("code", entity.code());
        view.put("version", entity.version());
        view.put("fields", entity.fields());
        return json.writeValueAsString(view);
    }

    private String table(String uri) {
        return carrier(uri, TargetKind.TABLE, TABLE, "meta://table/{application}/{name}");
    }

    private String api(String uri) {
        return carrier(uri, TargetKind.API, API, "meta://api/{application}/{code}");
    }

    private String carrier(String uri, TargetKind kind, Pattern pattern, String template) {
        String[] parts = capture(uri, pattern, template);
        String application = parts[0];
        String name = parts[1];
        Materialization materialization = materializations.findByTarget(new Code(application), kind, name)
                .orElseThrow(() -> new NotFoundException(
                        kind.name() + " carrier not found: " + application + "." + name));
        DescribeResponse entity = mapper.describe(describe.execute(new DescribeUseCase.Command(
                MetadataKind.ENTITY, materialization.entityCode().value(),
                materialization.entityVersion().toString())));
        Map<String, DescribeResponse.FieldView> fields = new LinkedHashMap<>();
        for (DescribeResponse.FieldView field : entity.fields()) {
            fields.put(field.code(), field);
        }
        List<Map<String, Object>> columns = new ArrayList<>();
        for (FieldMapping mapping : materialization.fieldMappings()) {
            DescribeResponse.FieldView field = fields.get(mapping.fieldCode().value());
            if (field != null) {
                columns.add(column(mapping, field));
            }
        }

        Map<String, Object> view = new LinkedHashMap<>();
        view.put("kind", kind.name());
        view.put("application", application);
        view.put(kind == TargetKind.TABLE ? "name" : "code", name);
        view.put("materializationId", materialization.id().toString());
        view.put("entityCode", materialization.entityCode().value());
        view.put("entityVersion", materialization.entityVersion().toString());
        view.put("dialect", materialization.dialectCode());
        view.put("fields", columns);
        view.put("omittedFields", materialization.omittedFields().stream()
                .map(item -> Map.of("fieldCode", item.fieldCode().value(), "reason", item.reason()))
                .toList());
        view.put("placement", materialization.placement());
        artifact(application, name, kind).ifPresent(artifact -> view.put("artifact", Map.of(
                "ref", artifact.ref(),
                "kind", artifact.kind().name(),
                "contentHash", artifact.contentHash())));
        return json.writeValueAsString(view);
    }

    private Optional<Artifact> artifact(String application, String name, TargetKind kind) {
        String ref = application + "." + name;
        return artifacts.findByApplication(new Code(application)).stream()
                .filter(artifact -> artifact.ref().equals(ref) && artifact.kind() == kind)
                .findFirst();
    }

    private static Map<String, Object> column(FieldMapping mapping, DescribeResponse.FieldView field) {
        Map<String, Object> column = new LinkedHashMap<>();
        column.put("name", mapping.targetField());
        column.put("entityField", field.code());
        column.put("dataType", field.dataType());
        column.put("required", field.required());
        column.put("length", mapping.length() == null ? field.length() : mapping.length());
        column.put("precision", mapping.precision() == null ? field.precision() : mapping.precision());
        column.put("scale", mapping.scale() == null ? field.scale() : mapping.scale());
        column.put("nullable", mapping.nullable() == null ? !field.required() : mapping.nullable());
        column.put("masking", mapping.masking().name());
        column.put("identity", field.identity());
        column.put("sensitivity", field.sensitivity());
        column.put("dictionary", field.dictionary());
        return column;
    }

    /** Applies the 32KB budget; oversized bodies become a valid JSON envelope with an excerpt. */
    static String fit(JsonMapper mapper, String uri, String value) {
        if (value.getBytes(StandardCharsets.UTF_8).length <= MAX_CONTENT_BYTES) {
            return value;
        }
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("truncated", true);
        envelope.put("uri", truncateUtf8(uri, 1024));
        envelope.put("message", TRUNCATION_HINT);
        envelope.put("excerpt", truncateUtf8(value, 12 * 1024));
        String rendered = mapper.writeValueAsString(envelope);
        // Escaping a pathological body can grow the envelope again; shrink until the budget holds.
        while (rendered.getBytes(StandardCharsets.UTF_8).length > MAX_CONTENT_BYTES) {
            String excerpt = String.valueOf(envelope.get("excerpt"));
            if (excerpt.isEmpty()) {
                break;
            }
            envelope.put("excerpt", truncateUtf8(excerpt, excerpt.getBytes(StandardCharsets.UTF_8).length / 2));
            rendered = mapper.writeValueAsString(envelope);
        }
        return rendered;
    }

    private static String truncateUtf8(String value, int maxBytes) {
        int bytes = 0;
        int index = 0;
        while (index < value.length()) {
            int codePoint = value.codePointAt(index);
            int size = new String(Character.toChars(codePoint)).getBytes(StandardCharsets.UTF_8).length;
            if (bytes + size > maxBytes) {
                break;
            }
            bytes += size;
            index += Character.charCount(codePoint);
        }
        return value.substring(0, index);
    }

    private static String[] capture(String uri, Pattern pattern, String template) {
        Matcher matcher = pattern.matcher(uri);
        if (!matcher.matches()) {
            throw invalid("URI does not match " + template + ": " + uri, uri);
        }
        String[] values = new String[matcher.groupCount()];
        for (int index = 0; index < values.length; index++) {
            values[index] = matcher.group(index + 1);
        }
        return values;
    }

    private static int usage(List<ListUseCase.Entry> entries, String code) {
        return entries.stream()
                .filter(entry -> entry.code().equals(code))
                .mapToInt(ListUseCase.Entry::usageCount)
                .findFirst()
                .orElse(0);
    }

    private static McpError notFound(String message, String uri) {
        return McpError.builder(McpSchema.ErrorCodes.RESOURCE_NOT_FOUND)
                .message(message)
                .data(Map.of("uri", uri))
                .build();
    }

    private static McpError invalid(String message, String uri) {
        return McpError.builder(McpSchema.ErrorCodes.INVALID_PARAMS)
                .message(message)
                .data(Map.of("uri", uri))
                .build();
    }
}
