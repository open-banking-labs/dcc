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
@Table(name = "dictionary_enum_value")
@IdClass(DictionaryEnumValueEntity.Key.class)
public class DictionaryEnumValueEntity {

    @Id
    @Column(name = "item_id")
    private UUID itemId;

    @Id
    private String code;

    @Column(nullable = false)
    private String label;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    protected DictionaryEnumValueEntity() {
    }

    public DictionaryEnumValueEntity(UUID itemId, String code, String label, int sortOrder) {
        this.itemId = itemId;
        this.code = code;
        this.label = label;
        this.sortOrder = sortOrder;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public static class Key implements Serializable {

        private UUID itemId;
        private String code;

        public Key() {
        }

        public Key(UUID itemId, String code) {
            this.itemId = itemId;
            this.code = code;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Key key)) {
                return false;
            }
            return Objects.equals(itemId, key.itemId) && Objects.equals(code, key.code);
        }

        @Override
        public int hashCode() {
            return Objects.hash(itemId, code);
        }
    }
}
