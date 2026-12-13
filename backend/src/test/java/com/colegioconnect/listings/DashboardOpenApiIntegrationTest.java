package com.colegioconnect.listings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import java.util.stream.StreamSupport;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

import com.colegioconnect.TestcontainersConfiguration;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class DashboardOpenApiIntegrationTest {

    @Autowired private org.springframework.test.web.servlet.MockMvc mockMvc;
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void fiveRoutesAndProposedDtoFieldsAppearInGeneratedContract() throws Exception {
        String body = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode api = mapper.readTree(body);
        JsonNode paths = api.path("paths");
        for (String route : new String[] {
                "/api/listings/feed", "/api/me/activity", "/api/institution/overview",
                "/api/company/dashboard", "/api/admin/review-queue"
        }) {
            assertThat(paths.path(route).has("get")).as(route).isTrue();
        }
        JsonNode schemas = api.path("components").path("schemas");
        assertThat(schemas.path("AuditEventResponse").path("properties").path("action").path("enum"))
                .anyMatch(value -> "POSTER_FLAG_CLEARED".equals(value.asText()));
        assertProperties(schemas, "FeedItem", "id", "title", "source", "sourceLabel", "postedAt",
                "deadline", "type", "summary", "tags");
        assertThat(paths.path("/api/listings/{id}/details").has("get")).isTrue();
        assertProperties(schemas, "ListingDetail", "id", "title", "source", "sourceLabel", "postedAt",
                "deadline", "type", "category", "categoryDetail", "summary", "tags", "organizationId");
        assertThat(schemas.path("ListingDetail").path("required").toString())
                .contains("id", "title", "deadline", "category")
                .doesNotContain("organizationId", "categoryDetail");
        assertThat(schemas.path("ListingDetail").toString())
                .doesNotContain("publisherUserId", "email", "password");
        // One detail contract: the older PR #142 record is not published alongside it.
        assertThat(schemas.has("Detail")).isFalse();
        assertProperties(schemas, "StudentActivityResponse", "activeResponses", "saved");
        // Saved listings (#23)
        assertThat(paths.path("/api/me/saved-listings").has("get")).isTrue();
        JsonNode savedItem = paths.path("/api/me/saved-listings/{listingId}");
        assertThat(savedItem.has("get") && savedItem.has("put") && savedItem.has("delete")).isTrue();
        assertProperties(schemas, "SavedListing", "listingId", "savedAt", "available", "listing");
        // listing is omitted, not null, when the saved listing is no longer available.
        assertThat(schemas.path("SavedListing").path("required"))
                .extracting(JsonNode::asString)
                .containsExactlyInAnyOrder("listingId", "savedAt", "available");
        assertProperties(schemas, "SavedState", "saved");
        assertThat(schemas.path("SavedState").path("required"))
                .extracting(JsonNode::asString).containsExactly("saved");
        assertProperties(schemas, "OfficeOverviewResponse", "stats", "recent");
        assertProperties(schemas, "CompanyDashboardResponse", "stats", "active", "attention");
        assertProperties(schemas, "ReviewQueueResponse", "stats", "items");
        for (String item : new String[] {"OfficeRecentItem", "CompanyActiveItem"}) {
            JsonNode schema = schemas.path(item);
            assertThat(schema.path("properties").path("sourceLabel").path("type").asText())
                    .as(item + ".sourceLabel type").isEqualTo("string");
            assertThat(schema.path("required")).as(item + ".sourceLabel required")
                    .anyMatch(property -> "sourceLabel".equals(property.asText()));
        }
        assertProperties(schemas, "ReviewQueueStats", "awaitingReview", "reportedListings",
                "pendingVerification");
        assertThat(schemas.path("FeedItem").path("required").toString())
                .contains("id", "title", "source", "sourceLabel", "postedAt", "deadline", "type", "summary", "tags");
        assertThat(schemas.path("ReviewQueueStats").path("required").toString())
                .contains("awaitingReview", "reportedListings", "pendingVerification");
        assertThat(schemas.path("OfficeRecentItem").path("properties")
                .path("newResponses").toString()).contains("null");
        assertThat(schemas.path("ReviewQueueItem").path("properties")
                .path("receivedAt").toString()).contains("null");
        JsonNode queueItem = schemas.path("ReviewQueueItem");
        assertThat(queueItem.path("required"))
                .anyMatch(property -> "sourceLabel".equals(property.asText()));
        assertThat(queueItem.path("properties").path("sourceLabel").path("type"))
                .extracting(JsonNode::asText).containsExactlyInAnyOrder("string", "null");
        JsonNode feedParameters = paths.path("/api/listings/feed").path("get").path("parameters");
        String feedText = feedParameters.toString();
        assertThat(feedText).contains("category", "keyword", "sourceLabel", "organizationId",
                "deadlineOnOrBefore", "type").doesNotContain("\"name\":\"field\"");
        boolean deprecatedAlias = StreamSupport.stream(feedParameters.spliterator(), false)
                .anyMatch(parameter -> "type".equals(parameter.path("name").asString())
                        && parameter.path("deprecated").asBoolean());
        assertThat(deprecatedAlias).isTrue();
        assertProperties(schemas, "CompanyStats", "activeListings", "responses", "approvalStatus");
        assertThat(schemas.path("CompanyStats").path("properties").has("profileStatus")).isFalse();
        assertThat(schemas.path("ReviewReason").toString()).doesNotContain("PROFILE_VERIFICATION");
        assertThat(paths.path("/api/institution/overview").path("get").path("parameters")
                .toString()).contains("organizationId");
        assertThat(paths.path("/api/company/dashboard").path("get").path("parameters")
                .toString()).contains("organizationId");
    }

    private void assertProperties(JsonNode schemas, String name, String... properties) {
        JsonNode schema = schemas.path(name).path("properties");
        for (String property : properties) {
            assertThat(schema.has(property)).as(name + "." + property).isTrue();
        }
    }
}
