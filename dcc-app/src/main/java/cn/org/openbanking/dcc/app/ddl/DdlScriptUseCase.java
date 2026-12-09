package cn.org.openbanking.dcc.app.ddl;

import cn.org.openbanking.dcc.app.IdGenerator;
import cn.org.openbanking.dcc.domain.ddl.DdlScript;
import cn.org.openbanking.dcc.domain.ddl.DdlScriptStore;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.shared.ConflictException;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;

import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Appends Flyway-style scripts per target; replaying the same version transition is a no-op. */
public class DdlScriptUseCase {

    private static final Logger log = LoggerFactory.getLogger(DdlScriptUseCase.class);
    private static final Pattern VERSION = Pattern.compile("V(\\d+)");
    private static final int MAX_VERSION_ATTEMPTS = 3;

    private final DdlScriptStore store;
    private final DdlScriptRenderer renderer;
    private final IdGenerator ids;
    private final Clock clock;
    private final TenantProvider tenants;

    public DdlScriptUseCase(DdlScriptStore store, DdlScriptRenderer renderer, IdGenerator ids,
                            Clock clock, TenantProvider tenants) {
        this.store = store;
        this.renderer = renderer;
        this.ids = ids;
        this.clock = clock;
        this.tenants = tenants;
    }

    public DdlScript recordCreate(LogicalEntity entity, Materialization materialization) {
        String dialectCode = materialization.dialectCode();
        DdlScriptRenderer.Rendered rendered = renderer.renderCreate(entity, materialization, dialectCode);
        return append(materialization, null, entity.version().toString(), "CREATE", rendered, dialectCode);
    }

    /**
     * Kept for callers compiled against the old signature. The materialization is now the source of
     * truth for the dialect; the argument is ignored on purpose so a job cannot silently override it.
     */
    public DdlScript recordCreate(LogicalEntity entity, Materialization materialization, String ignoredDialect) {
        return recordCreate(entity, materialization);
    }

    public DdlScript recordUpgrade(LogicalEntity from, Materialization previous, LogicalEntity to,
                                   Materialization next) {
        String dialectCode = next.dialectCode();
        DdlScriptRenderer.Rendered rendered = renderer.renderAlter(from, previous, to, next, dialectCode);
        return append(next, previous.entityVersion().toString(), to.version().toString(), "ALTER", rendered,
                dialectCode);
    }

    /**
     * Kept for callers compiled against the old signature. The new materialization is the source of
     * truth for the dialect; the argument is ignored on purpose.
     */
    public DdlScript recordUpgrade(LogicalEntity from, Materialization previous, LogicalEntity to,
                                   Materialization next, String ignoredDialect) {
        return recordUpgrade(from, previous, to, next);
    }

    public List<DdlScript> list() {
        return sorted(store.findAll());
    }

    public List<DdlScript> list(String applicationCode, String targetRef) {
        return sorted(store.findAll().stream()
                .filter(script -> applicationCode == null || applicationCode.isBlank()
                        || script.applicationCode().equals(applicationCode.trim()))
                .filter(script -> targetRef == null || targetRef.isBlank()
                        || script.targetRef().equals(targetRef.trim()))
                .toList());
    }

    public List<DdlScript> findByTarget(String applicationCode, String targetRef) {
        return sorted(store.findByTarget(applicationCode, targetRef));
    }

    private DdlScript append(Materialization materialization, String fromVersion, String toVersion,
                             String kind, DdlScriptRenderer.Rendered rendered, String dialectCode) {
        String application = materialization.applicationCode().value();
        String targetRef = materialization.targetName();
        String entityCode = materialization.entityCode().value();
        for (int attempt = 1; attempt <= MAX_VERSION_ATTEMPTS; attempt++) {
            List<DdlScript> existing = store.findByTarget(application, targetRef);
            DdlScript duplicate = sameChange(existing, entityCode, fromVersion, toVersion);
            if (duplicate != null) {
                return duplicate;
            }
            DdlScript script = DdlScript.create(ids.next(), tenants.current(), application, targetRef, entityCode,
                    fromVersion, toVersion, nextVersion(existing), kind + ": " + rendered.description(),
                    dialectCode, rendered.script(), rendered.requiresReview(), clock.instant());
            try {
                return store.save(script);
            } catch (DuplicateKeyException conflict) {
                log.warn("DDL script version conflict for {}/{} (attempt {}/{})",
                        application, targetRef, attempt, MAX_VERSION_ATTEMPTS);
                DdlScript raced = sameChange(store.findByTarget(application, targetRef), entityCode,
                        fromVersion, toVersion);
                if (raced != null) {
                    return raced;
                }
                if (attempt == MAX_VERSION_ATTEMPTS) {
                    throw new ConflictException("DDL script version allocation conflicted after "
                            + MAX_VERSION_ATTEMPTS + " attempts for " + application + "/" + targetRef);
                }
            }
        }
        throw new ConflictException("DDL script version allocation conflicted for "
                + application + "/" + targetRef);
    }

    private static DdlScript sameChange(List<DdlScript> existing, String entityCode, String fromVersion,
                                        String toVersion) {
        return existing.stream()
                .filter(script -> script.isSameChange(entityCode, fromVersion, toVersion))
                .findFirst().orElse(null);
    }

    private static String nextVersion(List<DdlScript> existing) {
        int last = existing.stream()
                .map(DdlScript::scriptVersion)
                .map(VERSION::matcher)
                .filter(Matcher::matches)
                .mapToInt(matcher -> Integer.parseInt(matcher.group(1)))
                .max().orElse(0);
        return String.format(Locale.ROOT, "V%03d", last + 1);
    }

    private static List<DdlScript> sorted(List<DdlScript> scripts) {
        return scripts.stream()
                .sorted(Comparator.comparing(DdlScript::applicationCode)
                        .thenComparing(DdlScript::targetRef)
                        .thenComparing(DdlScript::scriptVersion))
                .toList();
    }
}
