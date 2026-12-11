package com.colegioconnect.listings;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Public detail of one discoverable listing (#21). It carries the feed fields plus the stable
 * category value, the closing time and the public owner reference; it never carries publisher
 * account, contact or student data (I7). It supersedes the smaller detail record from PR #142
 * and keeps all of that record's fields: {@code title}, {@code summary}, {@code category},
 * {@code categoryDetail} and {@code deadline}.
 */
@Schema(requiredProperties = {"id", "title", "source", "sourceLabel", "postedAt", "deadline",
        "type", "category", "summary", "tags"})
public record ListingDetail(
        UUID id,
        String title,
        @Schema(description = "Public name of the publishing organization or capstone team.")
        String source,
        @Schema(description = "Display trust label, as in FeedItem.sourceLabel.")
        String sourceLabel,
        Instant postedAt,
        @Schema(description = "Closing time; the listing leaves discovery at this instant.")
        Instant deadline,
        @Schema(description = "Display category label, as in FeedItem.type.")
        String type,
        OpportunityType category,
        @Schema(description = "Publisher's category-specific detail, such as the internship focus; "
                + "null when the publisher gave none.", nullable = true)
        String categoryDetail,
        @Schema(description = "Optional HTTPS form supplied by a research participation publisher.", nullable = true)
        String externalFormUrl,
        String summary,
        List<String> tags,
        @Schema(description = "Publishing organization, usable as the feed organizationId filter; "
                + "null for capstone team listings.", nullable = true)
        UUID organizationId) {
}
