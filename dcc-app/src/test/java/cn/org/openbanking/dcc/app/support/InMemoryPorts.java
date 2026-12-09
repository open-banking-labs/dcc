package cn.org.openbanking.dcc.app.support;

import cn.org.openbanking.dcc.app.IdGenerator;
import cn.org.openbanking.dcc.domain.artifact.Artifact;
import cn.org.openbanking.dcc.domain.artifact.ArtifactStore;
import cn.org.openbanking.dcc.domain.catalog.Concept;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.catalog.Reference;
import cn.org.openbanking.dcc.domain.catalog.ReferenceCounter;
import cn.org.openbanking.dcc.domain.catalog.ReferenceKind;
import cn.org.openbanking.dcc.domain.governance.AuditEntry;
import cn.org.openbanking.dcc.domain.governance.AuditStore;
import cn.org.openbanking.dcc.domain.governance.ChangeRequest;
import cn.org.openbanking.dcc.domain.governance.ChangeRequestReviewStore;
import cn.org.openbanking.dcc.domain.governance.ChangeRequestStatus;
import cn.org.openbanking.dcc.domain.governance.QualityRule;
import cn.org.openbanking.dcc.domain.governance.QualityRuleStore;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.MaterializationStore;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.model.ChangeRequestProposal;
import cn.org.openbanking.dcc.domain.model.ChangeRequestStore;
import cn.org.openbanking.dcc.domain.model.DictionaryConstraint;
import cn.org.openbanking.dcc.domain.model.EntityView;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** In-memory adapters used by the use-case tests; no Spring context and no database. */
public final class InMemoryPorts {

    private InMemoryPorts() {
    }

    public static final class Concepts implements ConceptRepository {

        private final Map<String, Concept> rows = new LinkedHashMap<>();

        @Override
        public Optional<Concept> findByCode(Code code) {
            return Optional.ofNullable(rows.get(code.value()));
        }

        @Override
        public Optional<Concept> findByAlias(String normalizedAlias) {
            return rows.values().stream()
                    .filter(concept -> concept.aliases().contains(normalizedAlias.toLowerCase(Locale.ROOT)))
                    .findFirst();
        }

        @Override
        public List<Reference> referencesOf(Code conceptCode) {
            return List.of();
        }

        @Override
        public Concept save(Concept concept) {
            rows.put(concept.code().value(), concept);
            return concept;
        }

        @Override
        public List<Concept> search(String query, int limit) {
            String needle = query.toLowerCase(Locale.ROOT);
            return rows.values().stream()
                    .filter(concept -> contains(needle, concept.code().value(), concept.name(),
                            concept.definition(), String.join(" ", concept.aliases())))
                    .limit(limit)
                    .toList();
        }
    }

    public static final class Dictionaries implements DictionaryRepository {

        private final Map<String, DictionaryItem> rows = new LinkedHashMap<>();

        @Override
        public Optional<DictionaryItem> findByCode(Code code) {
            return Optional.ofNullable(rows.get(code.value()));
        }

        @Override
        public List<Reference> referencesOf(Code dictionaryCode) {
            return List.of();
        }

        @Override
        public DictionaryItem save(DictionaryItem item) {
            rows.put(item.code().value(), item);
            return item;
        }

        @Override
        public List<DictionaryItem> search(String query, int limit) {
            String needle = query.toLowerCase(Locale.ROOT);
            return rows.values().stream()
                    .filter(item -> contains(needle, item.code().value(), item.name(),
                            item.pattern()))
                    .limit(limit)
                    .toList();
        }
    }

    public static final class Entities implements EntityRepository {

        private final Map<String, LogicalEntity> versions = new LinkedHashMap<>();
        private final Map<String, LogicalEntity> current = new LinkedHashMap<>();
        private final Map<String, LifecycleStatus> conceptStatuses = new LinkedHashMap<>();
        private final Dictionaries dictionaries;

        public Entities(Dictionaries dictionaries) {
            this.dictionaries = dictionaries;
        }

        public void putConcept(Code code, LifecycleStatus status) {
            conceptStatuses.put(code.value(), status);
        }

        @Override
        public LogicalEntity save(LogicalEntity entity) {
            versions.put(key(entity.code(), entity.version()), entity);
            current.put(entity.code().value(), entity);
            return entity;
        }

        @Override
        public Optional<LogicalEntity> find(Code code, SemVer version) {
            return Optional.ofNullable(versions.get(key(code, version)));
        }

        @Override
        public Optional<LogicalEntity> findCurrent(Code code) {
            return Optional.ofNullable(current.get(code.value()));
        }

        @Override
        public List<LogicalEntity> versions(Code code) {
            return versions.values().stream()
                    .filter(entity -> entity.code().equals(code))
                    .toList();
        }

        @Override
        public List<LogicalEntity> search(String query, int limit) {
            String needle = query.toLowerCase(Locale.ROOT);
            return current.values().stream()
                    .filter(entity -> contains(needle, entity.code().value(), entity.name(),
                            entity.description()))
                    .limit(limit)
                    .toList();
        }

        @Override
        public Optional<LifecycleStatus> conceptStatus(Code conceptCode) {
            return Optional.ofNullable(conceptStatuses.get(conceptCode.value()));
        }

        @Override
        public Optional<DictionaryConstraint> dictionary(Code dictionaryCode) {
            return dictionaries.findByCode(dictionaryCode).map(item -> new DictionaryConstraint(item.code(),
                    item.dataType(), item.required(), item.length(), item.precision(), item.scale(),
                    item.sensitivity(), item.status()));
        }

        @Override
        public Optional<EntityView> entity(Code entityCode) {
            return Optional.ofNullable(current.get(entityCode.value()))
                    .map(entity -> new EntityView(entity.code(), entity.extendsCode().orElse(null),
                            entity.version(), entity.status()));
        }

        public boolean hasVersion(String code, String version) {
            return versions.containsKey(code + "@" + version);
        }

        private static String key(Code code, SemVer version) {
            return code.value() + "@" + version;
        }
    }

    public static final class Artifacts implements ArtifactStore {

        private final Map<UUID, Artifact> rows = new LinkedHashMap<>();
        private final TenantProvider tenants;

        public Artifacts(TenantProvider tenants) {
            this.tenants = tenants;
        }

        @Override
        public Artifact save(Artifact artifact) {
            rows.put(artifact.id(), artifact);
            return artifact;
        }

        @Override
        public List<Artifact> findByApplication(Code applicationCode) {
            String prefix = applicationCode.value() + ".";
            return rows.values().stream()
                    .filter(row -> row.tenant().equals(tenants.current()))
                    .filter(row -> row.ref().startsWith(prefix))
                    .toList();
        }

        @Override
        public void deleteByMaterialization(UUID materializationId) {
            rows.values().removeIf(row -> row.tenant().equals(tenants.current())
                    && row.materializationId().equals(materializationId));
        }

        public int size() {
            return rows.size();
        }

        public List<Artifact> all() {
            return List.copyOf(rows.values());
        }
    }

    public static final class FixedTenantProvider implements TenantProvider {

        private final TenantId tenant;

        public FixedTenantProvider(TenantId tenant) {
            this.tenant = tenant;
        }

        @Override
        public TenantId current() {
            return tenant;
        }
    }

    public static final class ReferenceCounts implements ReferenceCounter {

        private final Map<String, Integer> counts = new LinkedHashMap<>();

        public void put(ReferenceKind kind, Code code, int count) {
            counts.put(kind.name() + ":" + code.value(), count);
        }

        @Override
        public int countFrom(ReferenceKind kind, Code code) {
            return counts.getOrDefault(kind.name() + ":" + code.value(), 0);
        }
    }

    public static final class Materializations implements MaterializationStore {

        private final Map<UUID, Materialization> rows = new LinkedHashMap<>();
        private final Map<String, UUID> targets = new LinkedHashMap<>();

        @Override
        public boolean exists(Code applicationCode, TargetKind targetKind, String targetName) {
            return targets.containsKey(targetKey(applicationCode, targetKind, targetName));
        }

        @Override
        public Materialization save(Materialization materialization) {
            rows.put(materialization.id(), materialization);
            targets.put(targetKey(materialization.applicationCode(), materialization.targetKind(),
                    materialization.targetName()), materialization.id());
            return materialization;
        }

        @Override
        public Materialization update(Materialization materialization) {
            Materialization stored = rows.get(materialization.id());
            if (stored == null) {
                throw new IllegalStateException("Materialization not found: " + materialization.id());
            }
            targets.remove(targetKey(stored.applicationCode(), stored.targetKind(), stored.targetName()));
            return save(materialization);
        }

        @Override
        public Optional<Materialization> findByTarget(Code applicationCode, TargetKind targetKind,
                                                      String targetName) {
            UUID id = targets.get(targetKey(applicationCode, targetKind, targetName));
            return id == null ? Optional.empty() : Optional.ofNullable(rows.get(id));
        }

        @Override
        public Optional<Materialization> findById(UUID id) {
            return Optional.ofNullable(rows.get(id));
        }

        @Override
        public List<Materialization> findByApplication(Code applicationCode) {
            return rows.values().stream()
                    .filter(row -> row.applicationCode().equals(applicationCode))
                    .toList();
        }

        @Override
        public List<Materialization> findAll() {
            return List.copyOf(rows.values());
        }

        public int size() {
            return rows.size();
        }

        public void remove(UUID id) {
            Materialization removed = rows.remove(id);
            if (removed != null) {
                targets.remove(targetKey(removed.applicationCode(), removed.targetKind(), removed.targetName()));
            }
        }

        private static String targetKey(Code application, TargetKind kind, String name) {
            return application.value() + "/" + kind + "/" + name;
        }
    }

    public static final class ChangeRequests implements ChangeRequestStore {

        private final Map<UUID, ChangeRequestProposal> rows = new LinkedHashMap<>();
        private final IdGenerator ids;

        public ChangeRequests(IdGenerator ids) {
            this.ids = ids;
        }

        @Override
        public UUID save(ChangeRequestProposal proposal, String message, Instant requestedAt) {
            UUID id = ids.next();
            rows.put(id, proposal);
            return id;
        }

        public List<ChangeRequestProposal> proposals() {
            return new ArrayList<>(rows.values());
        }
    }

    public static final class QualityRules implements QualityRuleStore {

        private final Map<String, QualityRule> rows = new LinkedHashMap<>();

        @Override
        public QualityRule save(QualityRule rule) {
            rows.put(rule.code().value(), rule);
            return rule;
        }

        @Override
        public Optional<QualityRule> findByCode(Code code) {
            return Optional.ofNullable(rows.get(code.value()));
        }

        @Override
        public List<QualityRule> findAll() {
            return List.copyOf(rows.values());
        }

        @Override
        public boolean deleteByCode(Code code) {
            return rows.remove(code.value()) != null;
        }
    }

    public static final class ChangeRequestReviews implements ChangeRequestReviewStore {

        private final Map<UUID, ChangeRequest> rows = new LinkedHashMap<>();

        public void put(ChangeRequest request) {
            rows.put(request.id(), request);
        }

        @Override
        public Optional<ChangeRequest> find(UUID id) {
            return Optional.ofNullable(rows.get(id));
        }

        @Override
        public List<ChangeRequest> findAll(ChangeRequestStatus status) {
            return rows.values().stream()
                    .filter(request -> status == null || request.status() == status)
                    .toList();
        }

        @Override
        public void save(ChangeRequest request) {
            rows.put(request.id(), request);
        }
    }

    public static final class Audits implements AuditStore {

        private final List<AuditEntry> entries = new ArrayList<>();

        @Override
        public void append(AuditEntry entry) {
            entries.add(entry);
        }

        public List<AuditEntry> entries() {
            return List.copyOf(entries);
        }
    }

    private static boolean contains(String needle, String... fields) {
        for (String field : fields) {
            if (field != null && field.toLowerCase(Locale.ROOT).contains(needle)) {
                return true;
            }
        }
        return false;
    }
}
