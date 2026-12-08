package com.colegioconnect.listings;

import java.util.UUID;

/** Implemented by #17 using current, persisted flag and source history in the submit transaction. */
@FunctionalInterface
public interface ListingPublicationPolicy {
    boolean canPublishDirectly(UUID publisherId, UUID listingId);
}
