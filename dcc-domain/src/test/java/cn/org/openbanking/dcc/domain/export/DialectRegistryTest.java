package cn.org.openbanking.dcc.domain.export;

import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** ADR-0011: dialects are registered by code, sorted, validated and replaceable. */
class DialectRegistryTest {

    @Test
    void requireFindsRegisteredCodeAndListsAllSortedByCode() {
        DialectRegistry registry = new DialectRegistry(List.of(
                dialect("MYSQL", "MySQL"), dialect("POSTGRESQL", "PostgreSQL")));

        assertThat(registry.require("mysql").code()).isEqualTo("MYSQL");
        assertThat(registry.all()).extracting(SqlDialect::code).containsExactly("MYSQL", "POSTGRESQL");
    }

    @Test
    void duplicateCodeFailsAtStartup() {
        assertThatThrownBy(() -> new DialectRegistry(List.of(
                dialect("MYSQL", "MySQL"), dialect("MYSQL", "Other MySQL"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MYSQL");
    }

    @Test
    void unknownCodeIsValidationFailedWithSupportedDetails() {
        DialectRegistry registry = new DialectRegistry(List.of(dialect("MYSQL", "MySQL")));

        assertThatThrownBy(() -> registry.require("DB2"))
                .isInstanceOf(ValidationFailedException.class)
                .satisfies(error -> {
                    assertThat(((DomainException) error).errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(((DomainException) error).details())
                            .containsEntry("violations", List.of("dialect"))
                            .containsEntry("supported", List.of("MYSQL"));
                });
    }

    private static SqlDialect dialect(String code, String displayName) {
        return new SqlDialect() {
            @Override
            public String code() {
                return code;
            }

            @Override
            public String displayName() {
                return displayName;
            }

            @Override
            public String quote(String identifier) {
                return "\"" + identifier + "\"";
            }

            @Override
            public String columnType(DataType type, Integer length, Integer precision, Integer scale) {
                return "varchar";
            }

            @Override
            public String tableSuffix(String schema, String table) {
                return "";
            }
        };
    }
}
