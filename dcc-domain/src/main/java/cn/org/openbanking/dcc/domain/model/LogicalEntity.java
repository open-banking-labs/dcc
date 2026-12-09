package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.ContentHash;
import cn.org.openbanking.dcc.domain.shared.DuplicateCodeException;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** L2 aggregate root. Immutable: every state change returns a new instance. */
public final class LogicalEntity {

    private final UUID id;
    private final Code code;
    private final String name;
    private final Code conceptCode;
    private final String description;
    private final SemVer version;
    private final LifecycleStatus status;
    private final Code extendsCode;
    private final List<LogicalField> fields;
    private final String contentHash;

    private LogicalEntity(UUID id, Code code, String name, Code conceptCode, String description, SemVer version,
                          LifecycleStatus status, Code extendsCode, List<LogicalField> fields, String contentHash) {
        this.id = Objects.requireNonNull(id, "id");
        this.code = Objects.requireNonNull(code, "code");
        this.name = Objects.requireNonNull(name, "name");
        this.conceptCode = Objects.requireNonNull(conceptCode, "conceptCode");
        this.description = description;
        this.version = Objects.requireNonNull(version, "version");
        this.status = Objects.requireNonNull(status, "status");
        this.extendsCode = extendsCode;
        this.fields = List.copyOf(fields);
        this.contentHash = Objects.requireNonNull(contentHash, "contentHash");
    }

    public static LogicalEntity create(UUID id, Code code, String name, Code conceptCode, String description,
                                       SemVer version, Code extendsCode, List<LogicalField> fields,
                                       ModelReferences references) {
        if (name == null || name.isBlank()) {
            throw new ValidationFailedException("name is required", "name");
        }
        if (fields == null || fields.isEmpty()) {
            throw new ValidationFailedException("Entity requires at least one field", "fields");
        }
        List<LogicalField> copiedFields = List.copyOf(fields);
        assertUniqueFieldCodes(copiedFields);
        assertSingleIdentity(copiedFields);
        LifecycleStatus conceptStatus = references.conceptStatus(conceptCode)
                .orElseThrow(() -> new NotFoundException("Concept not found: " + conceptCode.value()));
        if (conceptStatus == LifecycleStatus.DEPRECATED) {
            throw new ValidationFailedException("Concept is deprecated: " + conceptCode.value(), "conceptCode");
        }
        if (extendsCode != null) {
            assertPublishedParent(extendsCode, references);
            assertNoCycle(code, extendsCode, references);
        }
        return new LogicalEntity(id, code, name.trim(), conceptCode, description, version,
                LifecycleStatus.DRAFT, extendsCode, copiedFields, computeHash(code, version, extendsCode, copiedFields));
    }

    /**
     * Reconstitutes a stored snapshot. The canonical hash and field invariants are re-checked, so a
     * corrupted row is rejected before it can reach a use case.
     */
    public static LogicalEntity restore(UUID id, Code code, String name, Code conceptCode, String description,
                                        SemVer version, LifecycleStatus status, Code extendsCode,
                                        List<LogicalField> fields, String contentHash) {
        if (code == null || version == null || contentHash == null || status == null) {
            throw new ValidationFailedException("Entity snapshot is incomplete", "contentHash");
        }
        List<LogicalField> restoredFields = fields == null ? List.of() : List.copyOf(fields);
        assertUniqueFieldCodes(restoredFields);
        assertSingleIdentity(restoredFields);
        if (!computeHash(code, version, extendsCode, restoredFields).equals(contentHash)) {
            throw new ValidationFailedException("Entity snapshot hash mismatch", "contentHash");
        }
        return new LogicalEntity(id, code, name, conceptCode, description, version, status, extendsCode,
                restoredFields, contentHash);
    }

    public LogicalEntity publish() {
        if (!status.canTransitionTo(LifecycleStatus.ACTIVE)) {
            throw new ValidationFailedException("Entity cannot be published from " + status, "status");
        }
        return copy(LifecycleStatus.ACTIVE);
    }

    public LogicalEntity deprecate() {
        if (!status.canTransitionTo(LifecycleStatus.DEPRECATED)) {
            throw new ValidationFailedException("Entity cannot be deprecated from " + status, "status");
        }
        return copy(LifecycleStatus.DEPRECATED);
    }

    /** Adding an optional field is a compatible extension and bumps the minor version. */
    public VersionDecision addField(LogicalField field) {
        return addField(field, null);
    }

    /**
     * Adding a required field to a published entity is breaking, so it is only written when the
     * proposal carried by the change request has been approved.
     */
    public VersionDecision addField(LogicalField field, ChangeRequestApproval approval) {
        List<LogicalField> nextFields = new ArrayList<>(fields);
        nextFields.add(field);
        assertUniqueFieldCodes(nextFields);
        assertSingleIdentity(nextFields);
        if (status.isPublished() && field.required()) {
            ChangeRequestProposal proposal = addFieldProposal(field);
            if (approval == null || !approval.isApproved(proposal)) {
                throw new BreakingRequiresApprovalException(
                        "Adding a required field requires an approved ChangeRequest", proposal);
            }
        }
        SemVer nextVersion = version.nextMinor();
        LogicalEntity next = new LogicalEntity(id, code, name, conceptCode, description, nextVersion,
                LifecycleStatus.DRAFT, extendsCode, nextFields,
                computeHash(code, nextVersion, extendsCode, nextFields));
        return new VersionDecision(ChangeKind.COMPATIBLE, next, nextVersion, false);
    }

    /** Removing a published field is breaking: no new version is written without approval. */
    public VersionDecision removeField(Code fieldCode, ChangeRequestApproval approval) {
        LogicalField field = field(fieldCode)
                .orElseThrow(() -> new NotFoundException("Field not found: " + fieldCode.value()));
        if (status.isPublished()) {
            ChangeRequestProposal proposal = proposal("REMOVE_FIELD", fieldCode);
            if (approval == null || !approval.isApproved(proposal)) {
                throw new BreakingRequiresApprovalException(
                        "Removing a published field requires an approved ChangeRequest", proposal);
            }
        }
        List<LogicalField> nextFields = new ArrayList<>(fields);
        nextFields.removeIf(existing -> existing.code().equals(fieldCode));
        assertSingleIdentity(nextFields);
        SemVer nextVersion = version.nextMajor();
        LogicalEntity next = new LogicalEntity(id, code, name, conceptCode, description, nextVersion,
                LifecycleStatus.DRAFT, extendsCode, nextFields,
                computeHash(code, nextVersion, extendsCode, nextFields));
        return new VersionDecision(ChangeKind.BREAKING, next, nextVersion, true);
    }

    /** A published field code cannot be renamed; create a new field and deprecate the old one instead. */
    public LogicalEntity renameField(Code oldCode, Code newCode) {
        LogicalField existing = field(oldCode)
                .orElseThrow(() -> new NotFoundException("Field not found: " + oldCode.value()));
        if (status.isPublished()) {
            throw new FieldCodeImmutableException("Published field code cannot be renamed: " + oldCode.value(),
                    oldCode.value());
        }
        List<LogicalField> nextFields = new ArrayList<>(fields);
        nextFields.set(nextFields.indexOf(existing), existing.renamed(newCode));
        assertUniqueFieldCodes(nextFields);
        return new LogicalEntity(id, code, name, conceptCode, description, version, status, extendsCode,
                nextFields, computeHash(code, version, extendsCode, nextFields));
    }

    public LogicalEntity withExtends(Code newParent, ModelReferences references) {
        return withExtends(newParent, references, null);
    }

    /**
     * Changing inheritance of a published entity is breaking: the caller must present an approved
     * proposal, and the applied change is written as a new major version.
     */
    public LogicalEntity withExtends(Code newParent, ModelReferences references,
                                     ChangeRequestApproval approval) {
        if (newParent != null) {
            assertPublishedParent(newParent, references);
            assertNoCycle(code, newParent, references);
        }
        if (status.isPublished()) {
            ChangeRequestProposal proposal = extendsProposal(newParent);
            if (approval == null || !approval.isApproved(proposal)) {
                throw new BreakingRequiresApprovalException(
                        "Changing inheritance of a published entity requires an approved ChangeRequest",
                        proposal);
            }
        }
        SemVer nextVersion = approval == null ? version : version.nextMajor();
        LifecycleStatus nextStatus = approval == null ? status : LifecycleStatus.DRAFT;
        return new LogicalEntity(id, code, name, conceptCode, description, nextVersion, nextStatus, newParent,
                fields, computeHash(code, nextVersion, newParent, fields));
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

    public Code conceptCode() {
        return conceptCode;
    }

    public String description() {
        return description;
    }

    public SemVer version() {
        return version;
    }

    public LifecycleStatus status() {
        return status;
    }

    public Optional<Code> extendsCode() {
        return Optional.ofNullable(extendsCode);
    }

    public List<LogicalField> fields() {
        return fields;
    }

    public Optional<LogicalField> field(Code fieldCode) {
        return fields.stream().filter(field -> field.code().equals(fieldCode)).findFirst();
    }

    public String contentHash() {
        return contentHash;
    }

    private LogicalEntity copy(LifecycleStatus nextStatus) {
        return new LogicalEntity(id, code, name, conceptCode, description, version, nextStatus, extendsCode,
                fields, contentHash);
    }

    private ChangeRequestProposal proposal(String operation, Code affectedCode) {
        Map<String, Object> diff = new LinkedHashMap<>();
        diff.put("op", operation);
        if (affectedCode != null) {
            diff.put("fieldCode", affectedCode.value());
        }
        return new ChangeRequestProposal(code, version, ChangeKind.BREAKING, diff, "PENDING");
    }

    /** The diff carries the whole field definition so approval can apply it without the request payload. */
    private ChangeRequestProposal addFieldProposal(LogicalField field) {
        Map<String, Object> diff = new LinkedHashMap<>();
        diff.put("op", "ADD_REQUIRED_FIELD");
        diff.put("fieldCode", field.code().value());
        diff.put("field", field.definition());
        return new ChangeRequestProposal(code, version, ChangeKind.BREAKING, diff, "PENDING");
    }

    private ChangeRequestProposal extendsProposal(Code newParent) {
        Map<String, Object> diff = new LinkedHashMap<>();
        diff.put("op", "CHANGE_EXTENDS");
        if (newParent != null) {
            diff.put("parentCode", newParent.value());
        }
        return new ChangeRequestProposal(code, version, ChangeKind.BREAKING, diff, "PENDING");
    }

    private static void assertUniqueFieldCodes(List<LogicalField> fields) {
        Set<String> seen = new HashSet<>();
        for (LogicalField field : fields) {
            if (!seen.add(field.code().value())) {
                throw new DuplicateCodeException("Field code is not unique: " + field.code().value());
            }
        }
    }

    private static void assertSingleIdentity(List<LogicalField> fields) {
        long identities = fields.stream().filter(LogicalField::identity).count();
        if (identities != 1) {
            throw new IdentityAmbiguousException("Entity must have exactly one identity field, found " + identities);
        }
    }

    private static void assertPublishedParent(Code parentCode, ModelReferences references) {
        EntityView parent = references.entity(parentCode)
                .orElseThrow(() -> new NotFoundException("Parent entity not found: " + parentCode.value()));
        if (parent.status() == cn.org.openbanking.dcc.domain.shared.LifecycleStatus.DEPRECATED) {
            throw new ValidationFailedException("Parent entity must be published: " + parentCode.value(), "extendsCode");
        }
    }

    private static void assertNoCycle(Code self, Code parent, ModelReferences references) {
        Set<String> seen = new HashSet<>();
        Code current = parent;
        while (current != null) {
            if (current.equals(self) || !seen.add(current.value())) {
                throw new ExtendsCycleException("Inheritance cycle involving " + current.value());
            }
            Code lookup = current;
            EntityView view = references.entity(lookup)
                    .orElseThrow(() -> new NotFoundException("Parent entity not found: " + lookup.value()));
            current = view.extendsCode();
        }
    }

    private static String computeHash(Code code, SemVer version, Code extendsCode, List<LogicalField> fields) {
        StringBuilder canonical = new StringBuilder(code.value()).append('@').append(version)
                .append("|extends=").append(extendsCode == null ? "" : extendsCode.value()).append('|');
        fields.stream().sorted(Comparator.comparing(field -> field.code().value()))
                .forEach(field -> canonical.append(field.canonical()).append(';'));
        return ContentHash.sha256(canonical.toString());
    }
}
