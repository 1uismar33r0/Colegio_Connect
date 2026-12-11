package com.colegioconnect.listings;

import java.time.Instant;
import java.util.UUID;

/** Snapshot of a listing row held FOR UPDATE for the duration of a command. */
record LifecycleListing(UUID id, UUID publisherId, UUID organizationId, UUID teamId,
                        TrustLabel source, OpportunityType category, ListingStatus status,
                        Instant deadline) {
}
