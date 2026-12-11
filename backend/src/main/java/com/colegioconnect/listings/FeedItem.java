package com.colegioconnect.listings;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"id", "title", "source", "sourceLabel", "postedAt", "deadline", "type",
        "summary", "tags"})
public record FeedItem(UUID id, String title, String source, String sourceLabel, Instant postedAt,
                       @Schema(description = "Closing time; the listing leaves discovery at this instant.")
                       Instant deadline,
                       String type, String summary, List<String> tags) {
}
