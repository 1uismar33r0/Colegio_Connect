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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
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
        var result = mockMvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                        .content(loginJson(EMAIL, TEST_PASSWORD))).andExpect(status().isOk()).andReturn();
        var identity = JSON.readTree(result.getResponse().getContentAsString());
        assertThat(identity.propertyNames()).containsExactlyInAnyOrder("id", "email", "accountType", "roles");
        assertThat(identity.get("email").asString()).isEqualTo(EMAIL);
        return (MockHttpSession) result.getRequest().getSession(false);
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
        assertThat(perform(put(SAVED + "/" + listing).with(csrf()), student, 204)).isEmpty();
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

    @Autowired TeamPublishing teams;

    @Test void projectsNeverExposeMembershipThroughDiscoveryOrSavedRows() throws Exception {
        var owner = student();
        var member = activeVerifiedUser("peer@upr.edu", Role.STUDENT);
        var moderator = activeVerifiedUser("moderator@upr.edu", Role.MODERATOR);
        var sponsor = company(ApprovalStatus.APPROVED);
        var browser = login(sponsor.user(), status().isOk());
        var peer = login(member, status().isOk());
        teams.invite(owner.id(), owner.team(), member.getEmail());
        teams.accept(member.getId(), owner.team(), "PrivateAlias");
        UUID id = teams.save(owner.id(), owner.team(), null, new TeamPublishing.ProjectDraft(
                "Public project", "Stream monitoring", "Equipment", FUTURE, 0L));
        teams.transition(owner.id(), owner.team(), id, TeamPublishing.Command.SUBMIT, 0);
        String path = "/api/listings/" + id + "/details";
        String[] secrets = {owner.team().toString(), owner.id().toString(), owner.user().getEmail(),
                member.getId().toString(), member.getEmail(), "PrivateAlias"};
        scan(onlyRow(perform(get("/api/company/interests/organizations"), browser, 200)),
                Set.of("id", "name"), secrets);
        var team = onlyRow(perform(get("/api/student/teams"), peer, 200));
        assertThat(team.propertyNames()).containsExactlyInAnyOrder("id", "name", "access", "members", "projects");
        assertThat(team.toString()).doesNotContain("@", owner.id().toString(), member.getId().toString());
        var teammate = onlyRow(team.get("members").toString());
        scan(teammate, Set.of("id", "alias"), owner.id().toString(), member.getId().toString());
        assertThat(teammate.get("alias").asString()).isEqualTo("PrivateAlias");
        scan(onlyRow(team.get("projects").toString()),
                Set.of("id", "title", "description", "support", "deadline", "status", "version"), secrets);
        denied(perform(get("/api/student/teams"), browser, 403), secrets);
        denied(perform(get(path), browser, 404), secrets);
        lifecycle.moderate(moderator.getId(), id, ListingModeration.APPROVE);
        scan(onlyRow(perform(get("/api/listings/feed"), browser, 200)), FEED, secrets);
        scan(JSON.readTree(perform(get(path), browser, 200)),
                plus(FEED, "category", "categoryDetail", "organizationId", "externalFormUrl"), secrets);
        perform(put(SAVED + "/" + id).with(csrf()), peer, 204);
        scan(onlyRow(perform(get(SAVED), peer, 200)).get("listing"), FEED, secrets);
        lifecycle.moderate(moderator.getId(), id, ListingModeration.HIDE);
        assertThat(perform(get(SAVED), peer, 200)).doesNotContain("Public project", "Equipment", "PrivateAlias");
        denied(perform(get(path), browser, 404), secrets);
    }

    private static final String SAVED = "/api/me/saved-listings";

    @ParameterizedTest
    @ValueSource(strings = {"HIDDEN", "CLOSED", "REMOVED"})
    void savedResponsesRespectOwnershipAndVisibility(String state) throws Exception {
        var owner = company(ApprovalStatus.APPROVED);
        var publisher = login(owner.user(), status().isOk());
        var student = registerStudent();
        var other = login(activeVerifiedUser("second@upr.edu", Role.STUDENT), status().isOk());
        var id = listing(owner, "PUBLISHED", "INTERNSHIP", FUTURE);
        String path = SAVED + "/" + id;
        String[] secrets = {EMAIL, "second@upr.edu", owner.user().getEmail(), owner.id().toString(),
                userRepository.findByEmail(EMAIL).orElseThrow().getId().toString()};
        assertThat(perform(put(path).with(csrf()), student, 204)).isEmpty();
        for (var session : new MockHttpSession[]{null, publisher}) {
            for (var request : java.util.List.of(get(SAVED), get(path), put(path).with(csrf()), delete(path).with(csrf()))) {
                denied(perform(request, session, session == null ? 401 : 403), secrets);
            }
        }
        denied(perform(put(path), student, 403), secrets);
        denied(perform(delete(path), student, 403), secrets);
        String spoof = "?userId=" + secrets[4];
        assertThat(perform(get(SAVED + spoof), other, 200)).isEqualTo("[]");
        assertThat(JSON.readTree(perform(get(path + spoof), other, 200))).isEqualTo(JSON.readTree("{\"saved\":false}"));
        assertThat(perform(delete(path + spoof).with(csrf()), other, 204)).isEmpty();
        assertThat(JSON.readTree(perform(get(path), student, 200))).isEqualTo(JSON.readTree("{\"saved\":true}"));

        var row = onlyRow(perform(get(SAVED), student, 200));
        assertThat(row.propertyNames()).containsExactlyInAnyOrder("listingId", "savedAt", "available", "listing");
        assertThat(row.get("available").asBoolean()).isTrue();
        assertThat(row.get("listingId").asString()).isEqualTo(id.toString());
        java.time.Instant.parse(row.get("savedAt").asString());
        scan(row.get("listing"), FEED, secrets);
        assertThat(row.get("listing").get("id").asString()).isEqualTo(id.toString());

        jdbc.update("UPDATE listings SET status=? WHERE id=?", state, id);
        var unavailable = onlyRow(perform(get(SAVED), student, 200));
        assertThat(unavailable).isEqualTo(JSON.readTree("""
                {"listingId":"%s","savedAt":"%s","available":false}
                """.formatted(id, row.get("savedAt").asString())));
        for (var session : java.util.List.of(student, other)) {
            for (var request : java.util.List.of(put(path).with(csrf()), get("/api/listings/" + id + "/details"))) {
                String body = perform(request, session, 404);
                denied(body, secrets);
                assertThat(body).doesNotContain("Synthetic listing", "Synthetic summary");
            }
        }
        assertThat(perform(delete(path).with(csrf()), student, 204)).isEmpty();
        assertThat(perform(get(SAVED), student, 200)).isEqualTo("[]");
    }

    @Test
    void scanPublisherAndModeratorReadsWithUnrelatedStudent() throws Exception {
        var institution = office();
        var business = company(ApprovalStatus.APPROVED);
        var mod = login(activeVerifiedUser("reviewer@upr.edu", Role.MODERATOR), status().isOk());
        var student = registerStudent();
        String studentId = userRepository.findByEmail(EMAIL).orElseThrow().getId().toString();
        var officeId = listing(institution, "PUBLISHED", "JOB", FUTURE);
        // Dashboard SQL compares against the database clock, while discovery uses the fixture clock.
        var deadline = jdbc.queryForObject("SELECT CURRENT_TIMESTAMP + INTERVAL '1 day'", java.sql.Timestamp.class).toInstant();
        if (deadline.isBefore(FUTURE)) deadline = FUTURE;
        var companyId = listing(business, "PUBLISHED", "INTERNSHIP", deadline);
        var inReview = listing(business, "IN_REVIEW", "INTERNSHIP", FUTURE);
        String[] markers = {EMAIL, studentId, "GRADUATE"};
        for (var owner : java.util.List.of(institution, business)) {
            boolean isOffice = owner == institution;
            var publisher = login(owner.user(), status().isOk());
            String area = isOffice ? "/api/institution" : "/api/company";
            for (String path : java.util.List.of(area + "/listings", area + (isOffice ? "/overview" : "/dashboard"))) {
                String body = perform(get(path), publisher, 200);
                assertThat(body).contains((isOffice ? officeId : companyId).toString()).doesNotContain(markers);
                denied(perform(get(path), null, 401), markers);
                denied(perform(get(path), student, 403), markers);
            }
        }
        for (String suffix : java.util.List.of("companies", "companies/" + business.org().getId() + "/listings",
                "listings/" + inReview + "/moderation", "review-queue", "organizations/pending",
                "users?email=" + business.user().getEmail(), "users/" + business.id(), "users/offices", "role-assignments?userId=" + business.id(),
                "accounts/" + institution.id() + "/restrictions", "audit-events")) {
            String path = "/api/admin/" + suffix;
            denied(perform(get(path), null, 401), markers);
            denied(perform(get(path), student, 403), markers);
            // Audit actors/targets may legitimately include the student's ID.
            String body = perform(get(path), mod, 200);
            assertThat(body).doesNotContain(EMAIL, "GRADUATE", "passwordHash", "verificationCode");
            if (!suffix.equals("audit-events")) assertThat(body).doesNotContain(studentId);
        }
    }

    @Test
    void ownIdentityAndProfileNeverIncludeAnotherStudent() throws Exception {
        var student = registerStudent();
        var other = login(activeVerifiedUser("second@upr.edu", Role.STUDENT), status().isOk());
        String profile = "/api/student/application-profile";
        perform(put(profile).with(csrf()).contentType("application/json")
                .content("{\"studyArea\":\"SCIENCE\",\"studyLevel\":\"GRADUATE\"}"), student, 204);
        scan(JSON.readTree(perform(get(profile), student, 200)), Set.of("studyArea", "studyLevel"), EMAIL);
        assertThat(perform(get(profile), other, 200)).doesNotContain("SCIENCE", "GRADUATE", EMAIL);
        denied(perform(get(profile), null, 401), EMAIL, "GRADUATE");
        var user = JSON.readTree(perform(get("/api/auth/me"), student, 200));
        assertThat(user.propertyNames()).containsExactlyInAnyOrder("id", "email", "accountType", "roles");
        assertThat(user.get("email").asString()).isEqualTo(EMAIL);
        assertThat(perform(get("/api/auth/me"), other, 200)).doesNotContain(EMAIL, user.get("id").asString());
        denied(perform(get("/api/auth/me"), null, 401), EMAIL);
    }

    private static void denied(String body, String... privateValues) {
        if (!body.isBlank()) scan(JSON.readTree(body), Set.of("type", "title", "status", "detail", "instance"), privateValues);
    }
}
