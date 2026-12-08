package cn.org.openbanking.dcc.infra.persistence;

import cn.org.openbanking.dcc.domain.catalog.Reference;
import cn.org.openbanking.dcc.domain.catalog.ReferenceCounter;
import cn.org.openbanking.dcc.domain.catalog.ReferenceKind;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import cn.org.openbanking.dcc.infra.persistence.repo.ReferenceJpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Counts reference rows in the current tenant. ReferenceKind identifies the referencing side
 * (ENTITY or MATERIALIZATION), so a dictionary item's usageCount is the number of entity fields
 * pointing at it.
 */
@Repository
public class JpaReferenceCounter implements ReferenceCounter {

    private final ReferenceJpaRepository rows;
    private final TenantProvider tenants;

    public JpaReferenceCounter(ReferenceJpaRepository rows, TenantProvider tenants) {
        this.rows = rows;
        this.tenants = tenants;
    }

    @Override
    public int countFrom(ReferenceKind kind, Code code) {
        if (kind == null || code == null) {
            return 0;
        }
        return rows.countByTenantIdAndFromKindAndToCode(tenants.current().value(), kind.name(), code.value());
    }

    @Override
    public List<Reference> to(Code code) {
        if (code == null) {
            return List.of();
        }
        return rows.findByTenantIdAndToCode(tenants.current().value(), code.value()).stream()
                .map(row -> new Reference(ReferenceKind.valueOf(row.getFromKind()), row.getFromCode(),
                        row.getFromField()))
                .toList();
    }
}
