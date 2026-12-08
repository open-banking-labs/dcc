package cn.org.openbanking.dcc.domain.catalog;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DuplicateCodeException;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** L1 business concept aggregate. Immutable: every state change returns a new instance. */
public final class Concept {

    private static final int MAX_DEFINITION_LENGTH = 500;

    private final UUID id;
    private final Code code;
    private final String name;
    private final String definition;
    private final List<String> aliases;
    private final String domainCode;
    private final String owner;
    private final Sensitivity sensitivity;
    private final LifecycleStatus status;

    private Concept(UUID id, Code code, String name, String definition, List<String> aliases,
                    String domainCode, String owner, Sensitivity sensitivity, LifecycleStatus status) {
        this.id = Objects.requireNonNull(id, "id");
        this.code = Objects.requireNonNull(code, "code");
        this.name = Objects.requireNonNull(name, "name");
        this.definition = Objects.requireNonNull(definition, "definition");
        this.aliases = List.copyOf(aliases);
        this.domainCode = domainCode;
        this.owner = Objects.requireNonNull(owner, "owner");
        this.sensitivity = Objects.requireNonNull(sensitivity, "sensitivity");
        this.status = Objects.requireNonNull(status, "status");
    }

    public static Concept create(UUID id, Code code, String name, String definition, List<String> aliases,
                                 String domainCode, String owner, Sensitivity sensitivity, ConceptCatalog catalog) {
        requireNonBlank(name, "name");
        requireNonBlank(definition, "definition");
        if (definition.length() > MAX_DEFINITION_LENGTH) {
            throw new ValidationFailedException("Definition is too long", "definition must be at most 500 characters");
        }
        requireNonBlank(owner, "owner");
        if (sensitivity == null) {
            throw new ValidationFailedException("Sensitivity is required", "sensitivity");
        }
        List<String> normalizedAliases = normalizeAliases(aliases);
        if (catalog.findByCode(code).isPresent()) {
            throw new DuplicateCodeException("Concept code already exists: " + code.value());
        }
        for (String alias : normalizedAliases) {
            if (catalog.findByAlias(alias).isPresent()) {
                throw new DuplicateCodeException("Concept alias already exists: " + alias);
            }
        }
        return new Concept(id, code, name.trim(), definition.trim(), normalizedAliases,
                domainCode == null || domainCode.isBlank() ? null : domainCode.trim(),
                owner.trim(), sensitivity, LifecycleStatus.DRAFT);
    }

    /** Reconstitutes a stored aggregate; validation is identical to {@link #create}, status is preserved. */
    public static Concept restore(UUID id, Code code, String name, String definition, List<String> aliases,
                                  String domainCode, String owner, Sensitivity sensitivity, LifecycleStatus status) {
        Concept draft = create(id, code, name, definition, aliases, domainCode, owner, sensitivity, EMPTY_CATALOG);
        if (status == null) {
            throw new ValidationFailedException("Status is required", "status");
        }
        return new Concept(draft.id, draft.code, draft.name, draft.definition, draft.aliases, draft.domainCode,
                draft.owner, draft.sensitivity, status);
    }

    private static final ConceptCatalog EMPTY_CATALOG = new ConceptCatalog() {
        @Override
        public Optional<Concept> findByCode(Code code) {
            return Optional.empty();
        }

        @Override
        public Optional<Concept> findByAlias(String normalizedAlias) {
            return Optional.empty();
        }

        @Override
        public List<Reference> referencesOf(Code conceptCode) {
            return List.of();
        }
    };

    public Concept activate() {
        if (!status.canTransitionTo(LifecycleStatus.ACTIVE)) {
            throw new ValidationFailedException("Concept cannot be activated from " + status, "status");
        }
        return copy(LifecycleStatus.ACTIVE);
    }

    public Concept deprecate(ConceptCatalog catalog) {
        if (!status.canTransitionTo(LifecycleStatus.DEPRECATED)) {
            throw new ValidationFailedException("Concept cannot be deprecated from " + status, "status");
        }
        List<Reference> references = catalog.referencesOf(code);
        if (!references.isEmpty()) {
            throw new ConceptReferencedException("Concept is still referenced: " + code.value(), references);
        }
        return copy(LifecycleStatus.DEPRECATED);
    }

    public void assertDeletable(ConceptCatalog catalog) {
        List<Reference> references = catalog.referencesOf(code);
        if (!references.isEmpty()) {
            throw new ConceptReferencedException("Concept is still referenced: " + code.value(), references);
        }
        if (status.isPublished()) {
            throw new ValidationFailedException("Published concept cannot be deleted: " + code.value(), "status");
        }
    }

    public UUID id() {
        return id;
    }

    public Code code() {
        return code;
    }

    public String name() {
        return name;
    }

    public String definition() {
        return definition;
    }

    public List<String> aliases() {
        return aliases;
    }

    public String domainCode() {
        return domainCode;
    }

    public String owner() {
        return owner;
    }

    public Sensitivity sensitivity() {
        return sensitivity;
    }

    public LifecycleStatus status() {
        return status;
    }

    private Concept copy(LifecycleStatus nextStatus) {
        return new Concept(id, code, name, definition, aliases, domainCode, owner, sensitivity, nextStatus);
    }

    private static List<String> normalizeAliases(List<String> aliases) {
        if (aliases == null || aliases.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        for (String alias : aliases) {
            if (alias == null || alias.isBlank()) {
                throw new ValidationFailedException("Alias must not be blank", "aliases");
            }
            normalized.add(alias.trim().toLowerCase(Locale.ROOT));
        }
        return List.copyOf(normalized);
    }

    private static void requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ValidationFailedException(field + " is required", field);
        }
    }
}
