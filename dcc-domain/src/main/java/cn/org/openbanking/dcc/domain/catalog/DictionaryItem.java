package cn.org.openbanking.dcc.domain.catalog;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.DuplicateCodeException;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** L1 dictionary item aggregate. Immutable: every state change returns a new instance. */
public final class DictionaryItem {

    private final UUID id;
    private final Code code;
    private final String name;
    private final DataType dataType;
    private final Integer length;
    private final Integer precision;
    private final Integer scale;
    private final boolean required;
    private final String pattern;
    private final List<EnumValue> enumValues;
    private final Sensitivity sensitivity;
    private final LifecycleStatus status;

    private DictionaryItem(UUID id, Code code, String name, DataType dataType, Integer length,
                           Integer precision, Integer scale, boolean required, String pattern,
                           List<EnumValue> enumValues, Sensitivity sensitivity, LifecycleStatus status) {
        this.id = Objects.requireNonNull(id, "id");
        this.code = Objects.requireNonNull(code, "code");
        this.name = Objects.requireNonNull(name, "name");
        this.dataType = Objects.requireNonNull(dataType, "dataType");
        this.length = length;
        this.precision = precision;
        this.scale = scale;
        this.required = required;
        this.pattern = pattern;
        this.enumValues = List.copyOf(enumValues);
        this.sensitivity = Objects.requireNonNull(sensitivity, "sensitivity");
        this.status = Objects.requireNonNull(status, "status");
    }

    public static DictionaryItem create(UUID id, Code code, String name, DataType dataType,
                                        Integer length, Integer precision, Integer scale, boolean required,
                                        String pattern, List<EnumValue> enumValues, Sensitivity sensitivity,
                                        DictionaryCatalog catalog) {
        if (name == null || name.isBlank()) {
            throw new ValidationFailedException("name is required", "name");
        }
        if (dataType == null) {
            throw new ValidationFailedException("dataType is required", "dataType");
        }
        if (sensitivity == null) {
            throw new ValidationFailedException("sensitivity is required", "sensitivity");
        }
        if (catalog.findByCode(code).isPresent()) {
            throw new DuplicateCodeException("Dictionary code already exists: " + code.value());
        }
        validateConstraints(dataType, length, precision, scale, enumValues);
        validatePattern(pattern);
        return new DictionaryItem(id, code, name.trim(), dataType, length, precision, scale, required,
                pattern, enumValues == null ? List.of() : enumValues, sensitivity, LifecycleStatus.DRAFT);
    }

    /** Reconstitutes a stored aggregate; validation is identical to {@link #create}, status is preserved. */
    public static DictionaryItem restore(UUID id, Code code, String name, DataType dataType,
                                         Integer length, Integer precision, Integer scale, boolean required,
                                         String pattern, List<EnumValue> enumValues, Sensitivity sensitivity,
                                         LifecycleStatus status) {
        DictionaryItem draft = create(id, code, name, dataType, length, precision, scale, required, pattern,
                enumValues, sensitivity, EMPTY_CATALOG);
        if (status == null) {
            throw new ValidationFailedException("Status is required", "status");
        }
        return new DictionaryItem(draft.id, draft.code, draft.name, draft.dataType, draft.length, draft.precision,
                draft.scale, draft.required, draft.pattern, draft.enumValues, draft.sensitivity, status);
    }

    private static final DictionaryCatalog EMPTY_CATALOG = new DictionaryCatalog() {
        @Override
        public Optional<DictionaryItem> findByCode(Code code) {
            return Optional.empty();
        }

        @Override
        public List<Reference> referencesOf(Code dictionaryCode) {
            return List.of();
        }
    };

    public DictionaryItem activate() {
        if (!status.canTransitionTo(LifecycleStatus.ACTIVE)) {
            throw new ValidationFailedException("Dictionary item cannot be activated from " + status, "status");
        }
        return copy(LifecycleStatus.ACTIVE);
    }

    public DictionaryItem deprecate(DictionaryCatalog catalog) {
        if (!status.canTransitionTo(LifecycleStatus.DEPRECATED)) {
            throw new ValidationFailedException("Dictionary item cannot be deprecated from " + status, "status");
        }
        List<Reference> references = catalog.referencesOf(code);
        if (!references.isEmpty()) {
            throw new DictionaryReferencedException("Dictionary item is still referenced: " + code.value(), references);
        }
        return copy(LifecycleStatus.DEPRECATED);
    }

    public void assertDeletable(DictionaryCatalog catalog) {
        List<Reference> references = catalog.referencesOf(code);
        if (!references.isEmpty()) {
            throw new DictionaryReferencedException("Dictionary item is still referenced: " + code.value(), references);
        }
        if (status.isPublished()) {
            throw new ValidationFailedException("Published dictionary item cannot be deleted: " + code.value(), "status");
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

    public DataType dataType() {
        return dataType;
    }

    public Integer length() {
        return length;
    }

    public Integer precision() {
        return precision;
    }

    public Integer scale() {
        return scale;
    }

    public boolean required() {
        return required;
    }

    public String pattern() {
        return pattern;
    }

    public List<EnumValue> enumValues() {
        return enumValues;
    }

    public Sensitivity sensitivity() {
        return sensitivity;
    }

    public LifecycleStatus status() {
        return status;
    }

    private DictionaryItem copy(LifecycleStatus nextStatus) {
        return new DictionaryItem(id, code, name, dataType, length, precision, scale, required,
                pattern, enumValues, sensitivity, nextStatus);
    }

    private static void validateConstraints(DataType dataType, Integer length, Integer precision,
                                            Integer scale, List<EnumValue> enumValues) {
        boolean hasValues = enumValues != null && !enumValues.isEmpty();
        if (dataType == DataType.ENUM) {
            if (!hasValues) {
                throw new DictionaryTypeInvalidException("ENUM requires non-empty enumValues", dataType, "enumValues");
            }
            Set<String> seen = new HashSet<>();
            for (EnumValue value : enumValues) {
                if (value == null || value.code() == null || value.code().isBlank()
                        || value.label() == null || value.label().isBlank()) {
                    throw new ValidationFailedException("EnumValue requires code and label", "enumValues");
                }
                if (!seen.add(value.code())) {
                    throw new ValidationFailedException("Duplicate enum value code: " + value.code(), "enumValues");
                }
            }
        } else if (hasValues) {
            throw new DictionaryTypeInvalidException("Only ENUM may declare enumValues", dataType, "enumValues");
        }

        if (dataType == DataType.STRING) {
            if (length != null && length <= 0) {
                throw new ValidationFailedException("length must be positive", "length");
            }
            if (precision != null || scale != null) {
                throw new DictionaryTypeInvalidException("STRING cannot declare precision/scale", dataType, "precision/scale");
            }
        } else if (dataType == DataType.DECIMAL) {
            if (length != null) {
                throw new DictionaryTypeInvalidException("DECIMAL cannot declare length", dataType, "length");
            }
            if (precision != null && precision <= 0) {
                throw new ValidationFailedException("precision must be positive", "precision");
            }
            if (scale != null && scale < 0) {
                throw new ValidationFailedException("scale must be non-negative", "scale");
            }
            if (precision != null && scale != null && scale > precision) {
                throw new DictionaryTypeInvalidException("scale must not exceed precision", dataType, "scale");
            }
        } else if (length != null || precision != null || scale != null) {
            throw new DictionaryTypeInvalidException(dataType + " cannot declare length/precision/scale", dataType,
                    "length/precision/scale");
        }
    }

    private static void validatePattern(String pattern) {
        if (pattern == null || pattern.isBlank()) {
            return;
        }
        try {
            Pattern.compile(pattern);
        } catch (PatternSyntaxException e) {
            throw new ValidationFailedException("Invalid regular expression", "pattern");
        }
    }
}
