package cn.org.openbanking.dcc.metaref;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MetaRefValidatorTest {

    private final MetaRefLookup lookup = new FakeLookup();
    private final MetaRefValidator validator = new MetaRefValidator(lookup);

    @Test
    void validClassAndFieldAnchorsProduceNoViolations() {
        List<Violation> violations = validator.scan(List.of(ValidAnchor.class));

        assertTrue(violations.isEmpty());
    }

    @Test
    void unknownEntityIsReportedSeparatelyFromUnknownVersion() {
        List<Violation> violations = validator.scan(List.of(UnknownEntityAnchor.class));

        assertEquals(1, violations.size());
        assertEquals("UNKNOWN_ENTITY", violations.get(0).code());
        assertTrue(violations.get(0).target().contains("UnknownEntityAnchor"));
        assertTrue(violations.get(0).message().contains("absent"));
    }

    @Test
    void unknownVersionIsReportedWhenEntityExists() {
        List<Violation> violations = validator.scan(List.of(UnknownVersionAnchor.class));

        assertEquals(1, violations.size());
        assertEquals("UNKNOWN_VERSION", violations.get(0).code());
    }

    @Test
    void unknownFieldIsReportedWhenVersionExists() {
        List<Violation> violations = validator.scan(List.of(UnknownFieldAnchor.class));

        assertEquals(1, violations.size());
        assertEquals("UNKNOWN_FIELD", violations.get(0).code());
    }

    @Test
    void fieldAnchorRequiresEntityVersionAndFieldCode() {
        List<Violation> violations = validator.scan(List.of(IncompleteFieldAnchor.class));

        assertEquals(List.of("UNKNOWN_ENTITY", "UNKNOWN_VERSION", "UNKNOWN_FIELD"),
                violations.stream().map(Violation::code).toList());
    }

    @MetaRef(entityCode = "customer", version = "1.2.0")
    static class ValidAnchor {
        @MetaRef(entityCode = "customer", version = "1.2.0", fieldCode = "mobile")
        String mobile;
    }

    @MetaRef(entityCode = "absent", version = "1.2.0")
    static class UnknownEntityAnchor {
    }

    @MetaRef(entityCode = "customer", version = "9.9.9")
    static class UnknownVersionAnchor {
    }

    @MetaRef(entityCode = "customer", version = "1.2.0")
    static class UnknownFieldAnchor {
        @MetaRef(entityCode = "customer", version = "1.2.0", fieldCode = "absent")
        String absent;
    }

    static class IncompleteFieldAnchor {
        @MetaRef
        String mobile;
    }

    static final class FakeLookup implements MetaRefLookup {

        private final Set<String> entities = Set.of("customer");
        private final Set<String> versions = Set.of("customer@1.2.0");
        private final Set<String> fields = Set.of("customer@1.2.0@mobile");

        @Override
        public boolean entityExists(String entityCode) {
            return entities.contains(entityCode);
        }

        @Override
        public boolean entityVersionExists(String entityCode, String version) {
            return versions.contains(entityCode + "@" + version);
        }

        @Override
        public boolean fieldExists(String entityCode, String version, String fieldCode) {
            return fields.contains(entityCode + "@" + version + "@" + fieldCode);
        }
    }
}
