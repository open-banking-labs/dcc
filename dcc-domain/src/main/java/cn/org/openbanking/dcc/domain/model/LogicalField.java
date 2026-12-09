package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Immutable L2 field value object. Constraints may only be tightened against the dictionary. */
public final class LogicalField {

    private final Code code;
    private final String name;
    private final Code dictionaryCode;
    private final DataType inlineType;
    private final boolean required;
    private final Integer length;
    private final Integer precision;
    private final Integer scale;
    private final String derivedExpression;
    private final boolean identity;
    private final Sensitivity sensitivity;
    private final String description;

    private LogicalField(Code code, String name, Code dictionaryCode, DataType inlineType, boolean required,
                         Integer length, Integer precision, Integer scale, String derivedExpression,
                         boolean identity, Sensitivity sensitivity, String description) {
        this.code = Objects.requireNonNull(code, "code");
        this.name = Objects.requireNonNull(name, "name");
        this.dictionaryCode = dictionaryCode;
        this.inlineType = inlineType;
        this.required = required;
        this.length = length;
        this.precision = precision;
        this.scale = scale;
        this.derivedExpression = derivedExpression;
        this.identity = identity;
        this.sensitivity = Objects.requireNonNull(sensitivity, "sensitivity");
        this.description = description;
    }

    /** Field backed by a DictionaryItem. */
    public static LogicalField dictionary(Code code, String name, Code dictionaryCode, boolean required,
                                          Integer length, Integer precision, Integer scale, boolean identity,
                                          Sensitivity sensitivity, String description, ModelReferences references) {
        requireCommon(code, name, required, identity, sensitivity);
        if (dictionaryCode == null) {
            throw new FieldDictionaryMissingException("Dictionary-backed field requires dictionaryCode: " + code.value());
        }
        DictionaryConstraint upstream = references.dictionary(dictionaryCode)
                .orElseThrow(() -> new NotFoundException("Dictionary item not found: " + dictionaryCode.value()));
        if (!upstream.status().canBeNewlyReferenced()) {
            throw new ValidationFailedException("Deprecated dictionary item cannot be newly referenced: "
                    + dictionaryCode.value(), "dictionaryCode");
        }
        assertConstraintOrder(length, precision, scale);
        assertNotLooser(upstream, required, length, precision, scale);
        if (!sensitivity.atLeast(upstream.sensitivity())) {
            throw new SensitivityLoweredException("Field sensitivity is lower than dictionary item: " + code.value(),
                    "sensitivity");
        }
        return new LogicalField(code, name.trim(), dictionaryCode, null, required, length, precision, scale,
                null, identity, sensitivity, description);
    }

    /** Derived field: inline type plus expression, never backed by a dictionary item. */
    public static LogicalField derived(Code code, String name, DataType inlineType, String derivedExpression,
                                       boolean required, Integer length, Integer precision, Integer scale,
                                       Sensitivity sensitivity, String description) {
        requireCommon(code, name, required, false, sensitivity);
        if (inlineType == null || derivedExpression == null || derivedExpression.isBlank()) {
            throw new FieldTypeAmbiguousException("Derived field requires inlineType and derivedExpression: "
                    + code.value(), "inlineType/derivedExpression");
        }
        assertConstraintOrder(length, precision, scale);
        assertTypeConstraints(inlineType, length, precision, scale);
        return new LogicalField(code, name.trim(), null, inlineType, required, length, precision, scale,
                derivedExpression.trim(), false, sensitivity, description);
    }

    /** Reconstitutes a stored snapshot field; the dictionary/inline choice and constraints are re-checked. */
    public static LogicalField restore(Code code, String name, Code dictionaryCode, DataType inlineType,
                                       boolean required, Integer length, Integer precision, Integer scale,
                                       String derivedExpression, boolean identity, Sensitivity sensitivity,
                                       String description) {
        requireCommon(code, name, required, identity, sensitivity);
        if ((dictionaryCode == null) == (inlineType == null)) {
            throw new FieldTypeAmbiguousException("Exactly one of dictionaryCode/inlineType is required: "
                    + code.value(), "dictionaryCode/inlineType");
        }
        assertConstraintOrder(length, precision, scale);
        if (dictionaryCode != null) {
            if (derivedExpression != null) {
                throw new FieldTypeAmbiguousException("Dictionary field cannot be derived: " + code.value(),
                        "derivedExpression");
            }
        } else {
            if (derivedExpression == null || derivedExpression.isBlank()) {
                throw new FieldTypeAmbiguousException("Derived field requires an expression: " + code.value(),
                        "derivedExpression");
            }
            assertTypeConstraints(inlineType, length, precision, scale);
        }
        return new LogicalField(code, name.trim(), dictionaryCode, inlineType, required, length, precision, scale,
                derivedExpression == null || derivedExpression.isBlank() ? null : derivedExpression.trim(),
                identity, sensitivity, description);
    }

    public Code code() {
        return code;
    }

    public String name() {
        return name;
    }

    public Code dictionaryCode() {
        return dictionaryCode;
    }

    public DataType inlineType() {
        return inlineType;
    }

    public boolean required() {
        return required;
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

    public String derivedExpression() {
        return derivedExpression;
    }

    public boolean identity() {
        return identity;
    }

    public Sensitivity sensitivity() {
        return sensitivity;
    }

    public String description() {
        return description;
    }

    /**
     * Protocol-neutral definition of this field. A ChangeRequest diff must be self-contained: an
     * approval may be applied in a later request, after the original apply payload is gone.
     */
    public Map<String, Object> definition() {
        Map<String, Object> definition = new LinkedHashMap<>();
        definition.put("code", code.value());
        definition.put("name", name);
        if (dictionaryCode == null) {
            definition.put("inlineType", inlineType.name());
        } else {
            definition.put("dictionaryCode", dictionaryCode.value());
        }
        definition.put("required", required);
        if (length != null) {
            definition.put("length", length);
        }
        if (precision != null) {
            definition.put("precision", precision);
        }
        if (scale != null) {
            definition.put("scale", scale);
        }
        if (derivedExpression != null) {
            definition.put("derivedExpression", derivedExpression);
        }
        definition.put("identity", identity);
        definition.put("sensitivity", sensitivity.name());
        if (description != null) {
            definition.put("description", description);
        }
        return definition;
    }

    public String canonical() {
        return code.value() + "|" + (dictionaryCode == null ? inlineType.name() : dictionaryCode.value())
                + "|" + required + "|" + length + "|" + precision + "|" + scale + "|"
                + derivedExpression + "|" + identity + "|" + sensitivity.name();
    }

    LogicalField renamed(Code newCode) {
        return new LogicalField(newCode, name, dictionaryCode, inlineType, required, length, precision, scale,
                derivedExpression, identity, sensitivity, description);
    }

    private static void requireCommon(Code code, String name, boolean required, boolean identity,
                                      Sensitivity sensitivity) {
        if (code == null) {
            throw new ValidationFailedException("Field code is required", "code");
        }
        if (name == null || name.isBlank()) {
            throw new ValidationFailedException("Field name is required", "name");
        }
        if (sensitivity == null) {
            throw new ValidationFailedException("Field sensitivity is required", "sensitivity");
        }
        if (identity && !required) {
            throw new IdentityFieldInvalidException("Identity field must be required: " + code.value(), "identity");
        }
    }

    private static void assertConstraintOrder(Integer length, Integer precision, Integer scale) {
        if (length != null && length <= 0) {
            throw new ValidationFailedException("length must be positive", "length");
        }
        if (precision != null && precision <= 0) {
            throw new ValidationFailedException("precision must be positive", "precision");
        }
        if (scale != null && scale < 0) {
            throw new ValidationFailedException("scale must be non-negative", "scale");
        }
        if (precision != null && scale != null && scale > precision) {
            throw new ValidationFailedException("scale must not exceed precision", "scale");
        }
    }

    private static void assertTypeConstraints(DataType type, Integer length, Integer precision, Integer scale) {
        if (type == DataType.STRING) {
            if (precision != null || scale != null) {
                throw new ValidationFailedException("STRING cannot declare precision/scale", "precision/scale");
            }
        } else if (type == DataType.DECIMAL) {
            if (length != null) {
                throw new ValidationFailedException("DECIMAL cannot declare length", "length");
            }
        } else if (length != null || precision != null || scale != null) {
            throw new ValidationFailedException(type + " cannot declare length/precision/scale",
                    "length/precision/scale");
        }
    }

    private static void assertNotLooser(DictionaryConstraint upstream, boolean required, Integer length,
                                        Integer precision, Integer scale) {
        if (upstream.required() && !required) {
            throw new ConstraintLooserException("Required field cannot be optional: " + upstream.code().value(),
                    "required");
        }
        if (upstream.length() != null && length != null && length > upstream.length()) {
            throw new ConstraintLooserException("Field length exceeds dictionary length: " + upstream.code().value(),
                    "length");
        }
        if (upstream.precision() != null && precision != null && precision > upstream.precision()) {
            throw new ConstraintLooserException("Field precision exceeds dictionary precision: "
                    + upstream.code().value(), "precision");
        }
        // Contract: scale may only grow (more fractional precision).
        if (upstream.scale() != null && scale != null && scale < upstream.scale()) {
            throw new ConstraintLooserException("Field scale is lower than dictionary scale: "
                    + upstream.code().value(), "scale");
        }
    }
}
