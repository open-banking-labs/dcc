package cn.org.openbanking.dcc.metaref;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/** Scans RUNTIME-retained {@link MetaRef} anchors and reports violations against the platform. */
public final class MetaRefValidator {

    private final MetaRefLookup lookup;

    public MetaRefValidator(MetaRefLookup lookup) {
        this.lookup = Objects.requireNonNull(lookup, "lookup");
    }

    public static List<Violation> scan(Collection<Class<?>> classes, MetaRefLookup lookup) {
        return new MetaRefValidator(lookup).scan(classes);
    }

    public List<Violation> scan(Collection<Class<?>> classes) {
        List<Violation> violations = new ArrayList<>();
        if (classes == null) {
            return List.of();
        }
        for (Class<?> type : classes) {
            if (type == null) {
                continue;
            }
            MetaRef typeAnchor = type.getAnnotation(MetaRef.class);
            if (typeAnchor != null) {
                check(typeAnchor, type.getName(), false, violations);
            }
            for (Field field : type.getDeclaredFields()) {
                MetaRef fieldAnchor = field.getAnnotation(MetaRef.class);
                if (fieldAnchor != null) {
                    check(fieldAnchor, type.getName() + "." + field.getName(), true, violations);
                }
            }
        }
        return List.copyOf(violations);
    }

    private void check(MetaRef anchor, String target, boolean fieldAnchor, List<Violation> violations) {
        String entity = anchor.entityCode().trim();
        String version = anchor.version().trim();
        String fieldCode = anchor.fieldCode().trim();
        boolean complete = true;
        if (entity.isEmpty()) {
            violations.add(new Violation(Violation.UNKNOWN_ENTITY, target, "@MetaRef entityCode is required"));
            complete = false;
        }
        if (version.isEmpty()) {
            violations.add(new Violation(Violation.UNKNOWN_VERSION, target, "@MetaRef version is required"));
            complete = false;
        }
        if (fieldAnchor && fieldCode.isEmpty()) {
            violations.add(new Violation(Violation.UNKNOWN_FIELD, target, "@MetaRef fieldCode is required on a field"));
            complete = false;
        }
        if (!complete) {
            return;
        }
        if (!lookup.entityVersionExists(entity, version)) {
            String code = lookup.entityExists(entity) ? Violation.UNKNOWN_VERSION : Violation.UNKNOWN_ENTITY;
            String message = code.equals(Violation.UNKNOWN_VERSION)
                    ? "Unknown entity version: " + entity + "@" + version
                    : "Unknown entity: " + entity;
            violations.add(new Violation(code, target, message));
            return;
        }
        if (fieldAnchor && !lookup.fieldExists(entity, version, fieldCode)) {
            violations.add(new Violation(Violation.UNKNOWN_FIELD, target,
                    "Unknown field: " + entity + "@" + version + "." + fieldCode));
        }
    }
}
