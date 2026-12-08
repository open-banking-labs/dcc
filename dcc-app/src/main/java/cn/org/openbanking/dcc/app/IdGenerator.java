package cn.org.openbanking.dcc.app;

import java.util.UUID;

/** Supplies identities for aggregates created by a use case. */
@FunctionalInterface
public interface IdGenerator {

    UUID next();
}
