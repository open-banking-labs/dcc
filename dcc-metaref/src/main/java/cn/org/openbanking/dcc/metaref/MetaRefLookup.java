package cn.org.openbanking.dcc.metaref;

/** Platform access needed by the build-time validator; no Spring, no DCC module dependency. */
public interface MetaRefLookup {

    boolean entityVersionExists(String entityCode, String version);

    boolean fieldExists(String entityCode, String version, String fieldCode);

    /**
     * True when the entity code exists at all, used to tell UNKNOWN_ENTITY from UNKNOWN_VERSION.
     * Implementations should override this; the default treats an empty version as "any version".
     */
    default boolean entityExists(String entityCode) {
        return entityVersionExists(entityCode, "");
    }
}
