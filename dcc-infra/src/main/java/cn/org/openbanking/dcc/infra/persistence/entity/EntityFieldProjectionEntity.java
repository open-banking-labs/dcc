package cn.org.openbanking.dcc.infra.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "entity_field_projection")
@IdClass(EntityFieldProjectionEntity.Key.class)
public class EntityFieldProjectionEntity {

    @Id
    @Column(name = "entity_id")
    private UUID entityId;

    @Id
    private String version;

    @Id
    @Column(name = "field_code")
    private String fieldCode;

    @Column(name = "dictionary_code")
    private String dictionaryCode;

    @Column(nullable = false)
    private boolean required;

    @Column(nullable = false)
    private boolean identity;

    @Column(nullable = false)
    private String sensitivity;

    protected EntityFieldProjectionEntity() {
    }

    public EntityFieldProjectionEntity(UUID entityId, String version, String fieldCode, String dictionaryCode,
                                       boolean required, boolean identity, String sensitivity) {
        this.entityId = entityId;
        this.version = version;
        this.fieldCode = fieldCode;
        this.dictionaryCode = dictionaryCode;
        this.required = required;
        this.identity = identity;
        this.sensitivity = sensitivity;
    }

    public static class Key implements Serializable {

        private UUID entityId;
        private String version;
        private String fieldCode;

        public Key() {
        }

        public Key(UUID entityId, String version, String fieldCode) {
            this.entityId = entityId;
            this.version = version;
            this.fieldCode = fieldCode;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Key key)) {
                return false;
            }
            return Objects.equals(entityId, key.entityId) && Objects.equals(version, key.version)
                    && Objects.equals(fieldCode, key.fieldCode);
        }

        @Override
        public int hashCode() {
            return Objects.hash(entityId, version, fieldCode);
        }
    }
}
