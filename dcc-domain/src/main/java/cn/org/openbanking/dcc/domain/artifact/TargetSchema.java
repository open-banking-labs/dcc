package cn.org.openbanking.dcc.domain.artifact;

import java.util.Set;

/** Read-only view of the physical target database structure. */
public interface TargetSchema {

    boolean tableExists(String schema, String table);

    Set<String> columns(String schema, String table);
}
