package com.colegioconnect.listings;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One of the current student's saved listings (#23). A listing that has since closed, expired,
 * been hidden or lost its publisher's eligibility stays in the list so the student can remove it,
 * but carries no listing content: {@code available} is false and {@code listing} is omitted.
 */
@Schema(requiredProperties = {"listingId", "savedAt", "available"})
public record SavedListing(
        UUID listingId,
        Instant savedAt,
        @Schema(description = "True while the listing is discoverable in the feed.")
        boolean available,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        @Schema(description = "The public feed row; omitted when the listing is no longer available.")
        FeedItem listing) {
}
