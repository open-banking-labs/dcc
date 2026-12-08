package cn.org.openbanking.dcc.domain.materialize;

import cn.org.openbanking.dcc.domain.model.ConstraintLooserException;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

/** Immutable L3 field projection; target constraints may only be wider than the entity field's. */
public final class FieldMapping {

    private final Code fieldCode;
    private final String targetField;
    private final Integer length;
    private final Integer precision;
    private final Integer scale;
    private final Masking masking;
    private final Boolean nullable;

    private FieldMapping(Code fieldCode, String targetField, Integer length, Integer precision, Integer scale,
                         Masking masking, Boolean nullable) {
        this.fieldCode = fieldCode;
        this.targetField = targetField;
        this.length = length;
        this.precision = precision;
        this.scale = scale;
        this.masking = masking == null ? Masking.NONE : masking;
        this.nullable = nullable;
    }

    public static FieldMapping of(Code fieldCode, String targetField, Integer length, Integer precision,
                                  Integer scale, Masking masking, Boolean nullable) {
        if (fieldCode == null) {
            throw new ValidationFailedException("fieldCode is required", "fieldCode");
        }
        if (targetField == null || targetField.isBlank()) {
            throw new ValidationFailedException("targetField is required", "targetField");
        }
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
        return new FieldMapping(fieldCode, targetField.trim(), length, precision, scale, masking, nullable);
    }

    /** Checks this mapping against the upstream L2 field; sensitive means CONFIDENTIAL in the L1–L5 model. */
    void validateAgainst(LogicalField field) {
        if (field.sensitivity() == Sensitivity.CONFIDENTIAL && masking == Masking.NONE) {
            throw new MaskingMissingException(field.code().value());
        }
        if (length != null && field.length() != null && length < field.length()) {
            throw new TargetTypeNarrowedException(field.code().value(), "length");
        }
        if (precision != null && field.precision() != null && precision < field.precision()) {
            throw new TargetTypeNarrowedException(field.code().value(), "precision");
        }
        if (scale != null && field.scale() != null && scale < field.scale()) {
            throw new TargetTypeNarrowedException(field.code().value(), "scale");
        }
        if (field.required() && Boolean.TRUE.equals(nullable)) {
            throw new ConstraintLooserException("Required field cannot be nullable: " + field.code().value(),
                    "nullable");
        }
    }

    /** An unset nullable follows the field's requiredness. */
    public boolean allowsNull(LogicalField field) {
        return nullable != null ? nullable : !field.required();
    }

    public Code fieldCode() {
        return fieldCode;
    }

    public String targetField() {
        return targetField;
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

    public Masking masking() {
        return masking;
    }

    public Boolean nullable() {
        return nullable;
    }
}
