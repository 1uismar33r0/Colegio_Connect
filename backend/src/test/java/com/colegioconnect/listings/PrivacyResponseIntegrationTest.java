package com.colegioconnect.listings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import com.colegioconnect.TestcontainersConfiguration;
import com.colegioconnect.notifications.FakeEmailSender;
import com.colegioconnect.organizations.entity.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {"app.listings.close-cron=-", "app.mail.provider=fake"})
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ListingLifecycleFixtures.FixedTime.class})
class PrivacyResponseIntegrationTest extends ListingLifecycleFixtures {
    private static final String EMAIL = "privacy.student@upr.edu";
    private static final Set<String> FEED = Set.of("id", "title", "source", "sourceLabel", "postedAt",
            "deadline", "type", "summary", "tags");
    private static final Set<String> RECEIPT = Set.of("id", "listingId", "title", "organization", "status",
            "studyArea", "introduction", "submittedAt");
    private static final ObjectMapper JSON = new ObjectMapper();
    @Autowired FakeEmailSender mail;

    @AfterEach void clearResponses() {
        jdbc.update("DELETE FROM saved_listings");
        jdbc.update("DELETE FROM listing_responses");
        mail.clear();
    }

    private String perform(MockHttpServletRequestBuilder request, MockHttpSession session, int expected)
            throws Exception {
        if (session != null) request.session(session);
        return mockMvc.perform(request).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
    }

    private String postJson(String path, MockHttpSession session, String body, int expected) throws Exception {
        return perform(post(path).with(csrf()).contentType("application/json").content(body), session, expected);
    }

    private MockHttpSession registerStudent() throws Exception {
        mail.clear();
        postJson("/api/auth/register", null, loginJson(EMAIL, TEST_PASSWORD), 201);
        var code = Pattern.compile("\\d{6}").matcher(mail.getSentMessages().getLast().body());
        assertThat(code.find()).isTrue();
        postJson("/api/auth/verify", null, JSON.writeValueAsString(java.util.Map.of("email", EMAIL, "code", code.group())), 204);
        return login(EMAIL, TEST_PASSWORD, status().isOk());
    }

    // This contract permits only scalar fields and a string array of public tags.
    // Rejecting all other structures also catches a private object hidden under a public key.
    private static void scan(JsonNode row, Set<String> allowed, String... privateValues) {
        assertThat(row.isObject()).isTrue();
        assertThat(row.propertyNames()).isSubsetOf(allowed);
        for (String key : row.propertyNames()) {
            var value = row.get(key);
            if (key.equals("tags")) {
                assertThat(value.isArray()).isTrue();
                for (var tag : value) assertThat(tag.isString()).isTrue();
            } else {
                assertThat(value.isContainer()).as(key).isFalse();
            }
            for (String forbidden : privateValues) assertThat(value.toString()).doesNotContain(forbidden);
        }
    }

    private static JsonNode onlyRow(String body) {
        var rows = JSON.readTree(body);
        assertThat(rows.isArray()).isTrue();
        assertThat(rows.size()).isOne();
        return rows.get(0);
    }

    private static Set<String> plus(Set<String> base, String... extras) {
        var fields = new HashSet<>(base);
        fields.addAll(Set.of(extras));
        return fields;
    }

    private void receipts(String route, String detail, MockHttpSession publisher, MockHttpSession student,
                          String state, String publisherEmail) throws Exception {
        var rows = java.util.List.of(onlyRow(perform(get(route), publisher, 200)),
                JSON.readTree(perform(get(detail), publisher, 200)), onlyRow(perform(get("/api/student/applications"), student, 200)));
        for (var row : rows) {
            boolean accepted = state.equals("ACCEPTED");
            var fields = accepted ? plus(RECEIPT, "companyEmail", "studentEmail") : RECEIPT;
            assertThat(row.propertyNames()).containsExactlyInAnyOrderElementsOf(fields);
            scan(row, fields, "GRADUATE");
            assertThat(row.get("studyArea").asString()).isEqualTo("SCIENCE");
            assertThat(row.get("introduction").asString()).isEqualTo(state);
            for (String key : fields) {
                if (!key.equals("studentEmail")) assertThat(row.get(key).toString()).doesNotContain(EMAIL);
                if (!key.equals("companyEmail")) assertThat(row.get(key).toString()).doesNotContain(publisherEmail);
            }
            if (accepted) {
                assertThat(row.get("studentEmail").asString()).isEqualTo(EMAIL);
                assertThat(row.get("companyEmail").asString()).isEqualTo(publisherEmail);
            }
        }
    }

    @ParameterizedTest
    @CsvSource({"company,ACCEPT", "institution,ACCEPT", "company,DECLINE", "institution,DECLINE"})
    void scanResponsesAcrossTheConsentLifecycle(String area, String decision) throws Exception {
        boolean office = area.equals("institution");
        var owner = office ? office() : company(ApprovalStatus.APPROVED);
        var publisher = login(owner.user(), status().isOk());
        var student = registerStudent();
        UUID studentId = userRepository.findByEmail(EMAIL).orElseThrow().getId();
        String publisherEmail = owner.user().getEmail();
        String listing;
        if (office) {
            String draft = postJson("/api/institution/listings", publisher, """
                    {"title":"Synthetic listing","summary":"Synthetic summary","category":"JOB",
                     "categoryDetail":"Synthetic work","deadline":"%s","version":0}
                    """.formatted(FUTURE), 201);
            listing = JSON.readTree(draft).asString();
            assertThat(JSON.readTree(postJson("/api/institution/listings/" + listing + "/SUBMIT", publisher, "{}", 200))
                    .asString()).isEqualTo("PUBLISHED");
        } else {
            listing = listing(owner, "PUBLISHED", "INTERNSHIP", FUTURE).toString();
        }
        jdbc.update("INSERT INTO saved_listings(user_id,listing_id) VALUES (?,?)", studentId, UUID.fromString(listing));
        var activity = JSON.readTree(perform(get("/api/me/activity"), student, 200));
        assertThat(activity.propertyNames()).containsExactlyInAnyOrder("activeResponses", "saved");
        assertThat(activity.get("saved").asInt()).isOne();

        String fields = "{\"studyArea\":\"SCIENCE\",\"studyLevel\":\"GRADUATE\"}";
        perform(put("/api/student/application-profile").with(csrf()).contentType("application/json").content(fields), student, 204);
        String id = JSON.readTree(postJson("/api/listings/" + listing + "/applications", student,
                "{\"studyArea\":\"SCIENCE\"}", 200)).asString();
        String route = "/api/" + area + "/listings/" + listing + "/applicants";
        String detail = route + "/" + id;
        receipts(route, detail, publisher, student, "NONE", publisherEmail);
        postJson(detail + "/request-contact", publisher, JSON.writeValueAsString(java.util.Map.of("email", publisherEmail)), 204);
        receipts(route, detail, publisher, student, "REQUESTED", publisherEmail);
        if (decision.equals("DECLINE")) {
            postJson("/api/student/applications/" + id + "/decision", student, "{\"decision\":\"DECLINE\"}", 204);
            receipts(route, detail, publisher, student, "DECLINED", publisherEmail);
            postJson("/api/student/applications/" + id + "/withdraw", student, "{}", 204);
            assertThat(JSON.readTree(perform(get(route), publisher, 200)).size()).isZero();
            denied(perform(get(detail), publisher, 404), EMAIL, publisherEmail);
            return;
        }
        postJson("/api/student/applications/" + id + "/decision", student, "{\"decision\":\"ACCEPT\",\"email\":\"" + EMAIL + "\"}", 204);
        receipts(route, detail, publisher, student, "ACCEPTED", publisherEmail);

        String[] privateValues = {EMAIL, publisherEmail, studentId.toString(), owner.id().toString(), "SCIENCE", "GRADUATE"};
        for (String query : new String[]{"", "?keyword=Synthetic"}) {
            scan(onlyRow(perform(get("/api/listings/feed" + query), student, 200)), FEED, privateValues);
        }
        scan(JSON.readTree(perform(get("/api/listings/" + listing + "/details"), student, 200)),
                plus(FEED, "category", "categoryDetail", "organizationId", "externalFormUrl"), privateValues);

        var colleague = office ? activeVerifiedUser("peer@upr.edu") : companyMember("peer@example.test", owner.org()).user();
        if (office) assign(colleague, Role.INSTITUTIONAL, owner.org());
        var peer = login(colleague, status().isOk());
        var other = office ? activeVerifiedUser("other.office@upr.edu") :
                companyMember("other@example.test", organization("Other company", OrgType.EXTERNAL_COMPANY, ApprovalStatus.APPROVED)).user();
        if (office) assign(other, Role.INSTITUTIONAL, organization(ApprovalStatus.APPROVED));
        for (var outsider : java.util.List.of(peer, login(other, status().isOk()), student)) {
            for (String path : new String[]{route, detail}) denied(perform(get(path), outsider, 404), privateValues);
            denied(postJson(detail + "/request-contact", outsider, "{\"email\":\"peer@example.test\"}", 404), privateValues);
        }
        denied(perform(get(detail), null, 401), privateValues);
        jdbc.update("UPDATE users SET status='SUSPENDED' WHERE id=?", owner.id());
        denied(perform(get(detail), publisher, 403), privateValues);
        scan(onlyRow(perform(get("/api/student/applications"), student, 200)), RECEIPT, privateValues[0], publisherEmail);
        jdbc.update("UPDATE users SET status='ACTIVE' WHERE id=?", owner.id());
        jdbc.update("DELETE FROM role_assignments WHERE user_id=? AND organization_id=?", owner.id(), owner.org().getId());
        denied(perform(get(detail), publisher, 403), privateValues);
        scan(onlyRow(perform(get("/api/student/applications"), student, 200)), RECEIPT, EMAIL, publisherEmail);
    }

    private static void denied(String body, String... privateValues) {
        if (!body.isBlank()) scan(JSON.readTree(body), Set.of("type", "title", "status", "detail", "instance"), privateValues);
    }
}
