package cn.org.openbanking.dcc.infra.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.util.UUID;

@Entity
@Table(name = "concept_alias")
@IdClass(ConceptAliasEntity.Key.class)
public class ConceptAliasEntity {

    @Id
    @Column(name = "concept_id")
    private UUID conceptId;

    @Id
    private String alias;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    protected ConceptAliasEntity() {
    }

    public ConceptAliasEntity(UUID tenantId, UUID conceptId, String alias) {
        this.tenantId = tenantId;
        this.conceptId = conceptId;
        this.alias = alias;
    }

    public UUID getConceptId() {
        return conceptId;
    }

    public String getAlias() {
        return alias;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public static class Key implements Serializable {

        private UUID conceptId;
        private String alias;

        public Key() {
        }

        public Key(UUID conceptId, String alias) {
            this.conceptId = conceptId;
            this.alias = alias;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Key key)) {
                return false;
            }
            return java.util.Objects.equals(conceptId, key.conceptId) && java.util.Objects.equals(alias, key.alias);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(conceptId, alias);
        }
    }
}
