package cn.org.openbanking.dcc.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Persistence port for pending breaking-change requests. A BREAKING decision can only be recorded
 * here; it must never be written as a new entity version without approval.
 */
public interface ChangeRequestStore {

    UUID save(ChangeRequestProposal proposal, String message, Instant requestedAt);
}
