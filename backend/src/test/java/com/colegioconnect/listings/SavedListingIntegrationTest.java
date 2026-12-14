package com.colegioconnect.listings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.colegioconnect.TestcontainersConfiguration;
import com.colegioconnect.accounts.entity.AccountType;
import com.colegioconnect.accounts.entity.User;
import com.colegioconnect.accounts.entity.UserStatus;
import com.colegioconnect.organizations.entity.ApprovalStatus;
import com.colegioconnect.organizations.entity.OrgType;
import com.colegioconnect.organizations.entity.Organization;
import com.colegioconnect.organizations.entity.Role;
import com.colegioconnect.security.NegativeAuthorizationTestHarness;

/** Saved listings (#23, US7, I4): TC-23-AC1 save/unsave/revisit in all six categories. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, SavedListingIntegrationTest.FixedTime.class})
class SavedListingIntegrationTest extends NegativeAuthorizationTestHarness {
    private static final Instant NOW = Instant.parse("2026-11-09T00:00:00Z");
    private static final Instant POSTED = Instant.parse("2026-11-08T00:00:00Z");
    private static final String OPEN = "2026-11-20T00:00:00Z";
    private static final String SAVED = "/api/me/saved-listings";

    @Autowired private JdbcTemplate jdbc;

    @TestConfiguration static class FixedTime {
        @Bean @Primary Clock fixedSavedListingClock() { return Clock.fixed(NOW, ZoneOffset.UTC); }
    }

    @AfterEach void clearListings() {
        jdbc.update("DELETE FROM saved_listings");
        jdbc.update("DELETE FROM listing_responses");
        jdbc.update("DELETE FROM listings");
        jdbc.update("DELETE FROM capstone_teams");
    }

    /** One eligible listing per category, from all three trust labels. */
    private record Fixture(User office, Organization officeOrg, User representative, Organization company,
                           List<UUID> listings) {}

    private Fixture sixCategories() {
        Organization alpha = organization("Saved office", OrgType.UPRM_OFFICE, ApprovalStatus.APPROVED);
        Organization company = organization("Saved company", OrgType.EXTERNAL_COMPANY, ApprovalStatus.APPROVED);
        User office = activeVerifiedUser("saved.office@upr.edu"); assign(office, Role.INSTITUTIONAL, alpha);
        User representative = external("saved.company@example.com"); assign(representative, Role.COMPANY, company);
        User owner = activeVerifiedUser("saved.team@upr.edu", Role.STUDENT);
        UUID team = UUID.randomUUID();
        jdbc.update("INSERT INTO capstone_teams (id, name, owner_user_id) VALUES (?, 'Saved team', ?)",
                team, owner.getId());
        List<UUID> ids = List.of(
                add(office, alpha.getId(), null, "Saved job", "JOB", "VERIFIED_UPRM_INSTITUTION", "PUBLISHED", OPEN),
                add(office, alpha.getId(), null, "Saved internship", "INTERNSHIP", "VERIFIED_UPRM_INSTITUTION", "PUBLISHED", OPEN),
                add(office, alpha.getId(), null, "Saved co-op", "COOP", "VERIFIED_UPRM_INSTITUTION", "PUBLISHED", OPEN),
                add(representative, company.getId(), null, "Saved research", "RESEARCH_POSITION",
                        "APPROVED_EXTERNAL_COMPANY", "PUBLISHED", OPEN),
                add(representative, company.getId(), null, "Saved participation", "RESEARCH_PARTICIPATION",
                        "APPROVED_EXTERNAL_COMPANY", "PUBLISHED", OPEN),
                add(owner, null, team, "Saved capstone", "CAPSTONE", "VERIFIED_STUDENT_PROJECT", "PUBLISHED", OPEN));
        return new Fixture(office, alpha, representative, company, ids);
    }

    @Test void saveUnsaveAndRevisitWorkInAllSixCategories() throws Exception {
        Fixture fixture = sixCategories();
        User student = activeVerifiedUser("saved.student@upr.edu", Role.STUDENT);
        MockHttpSession session = login(student, status().isOk());
        List<String> labels = List.of("Job", "Internship", "Co-op", "Research position",
                "Research participation", "Capstone sponsorship");

        for (UUID id : fixture.listings()) {
            mockMvc.perform(put(SAVED + "/" + id).session(session).with(csrf()))
                    .andExpect(status().isNoContent());
            mockMvc.perform(get(SAVED + "/" + id).session(session))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.saved").value(true));
        }
        String body = mockMvc.perform(get(SAVED).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$[*].available").value(org.hamcrest.Matchers.everyItem(
                        org.hamcrest.Matchers.is(true))))
                .andExpect(jsonPath("$[*].listing.type").value(
                        org.hamcrest.Matchers.containsInAnyOrder(labels.toArray())))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("publisherUserId", "@upr.edu", "@example.com", "email");
        mockMvc.perform(get("/api/me/activity").session(session)).andExpect(jsonPath("$.saved").value(6));

        // Revisit: every saved listing still opens through the discovery detail endpoint.
        for (UUID id : fixture.listings()) {
            mockMvc.perform(get("/api/listings/" + id + "/details").session(session))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id.toString()));
        }

        for (UUID id : fixture.listings()) {
            mockMvc.perform(delete(SAVED + "/" + id).session(session).with(csrf()))
                    .andExpect(status().isNoContent());
            mockMvc.perform(get(SAVED + "/" + id).session(session))
                    .andExpect(jsonPath("$.saved").value(false));
        }
        mockMvc.perform(get(SAVED).session(session)).andExpect(jsonPath("$.length()").value(0));
        assertThat(savedRows(student)).isZero();
    }

    @Test void saveAndUnsaveAreIdempotent() throws Exception {
        UUID id = sixCategories().listings().getFirst();
        User student = activeVerifiedUser("saved.twice@upr.edu", Role.STUDENT);
        MockHttpSession session = login(student, status().isOk());
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(put(SAVED + "/" + id).session(session).with(csrf()))
                    .andExpect(status().isNoContent());
        }
        assertThat(savedRows(student)).isEqualTo(1);
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(delete(SAVED + "/" + id).session(session).with(csrf()))
                    .andExpect(status().isNoContent());
        }
        assertThat(savedRows(student)).isZero();
    }

    @Test void onlyDiscoverableListingsCanBeSaved() throws Exception {
        Fixture fixture = sixCategories();
        Organization office = fixture.officeOrg();
        Organization pending = organization("Pending saved company", OrgType.EXTERNAL_COMPANY, ApprovalStatus.PENDING);
        User pendingRep = external("saved.pending@example.com"); assign(pendingRep, Role.COMPANY, pending);
        User publisher = fixture.office();
        List<UUID> ineligible = List.of(
                add(publisher, office.getId(), null, "Secret hidden", "JOB", "VERIFIED_UPRM_INSTITUTION", "HIDDEN", OPEN),
                add(publisher, office.getId(), null, "Secret review", "JOB", "VERIFIED_UPRM_INSTITUTION", "IN_REVIEW", OPEN),
                add(publisher, office.getId(), null, "Secret draft", "JOB", "VERIFIED_UPRM_INSTITUTION", "DRAFT", OPEN),
                add(publisher, office.getId(), null, "Secret closed", "JOB", "VERIFIED_UPRM_INSTITUTION", "CLOSED", OPEN),
                add(publisher, office.getId(), null, "Secret rejected", "JOB", "VERIFIED_UPRM_INSTITUTION", "REJECTED", OPEN),
                add(publisher, office.getId(), null, "Secret expired", "JOB", "VERIFIED_UPRM_INSTITUTION", "PUBLISHED",
                        "2026-11-09T00:00:00Z"),
                add(pendingRep, pending.getId(), null, "Secret pending", "JOB", "APPROVED_EXTERNAL_COMPANY", "PUBLISHED", OPEN),
                UUID.randomUUID());
        User student = activeVerifiedUser("saved.ineligible@upr.edu", Role.STUDENT);
        MockHttpSession session = login(student, status().isOk());
        for (UUID id : ineligible) {
            String body = mockMvc.perform(put(SAVED + "/" + id).session(session).with(csrf()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404))
                    .andReturn().getResponse().getContentAsString();
            assertThat(body).as(id.toString()).doesNotContain("Secret");
        }
        assertThat(savedRows(student)).isZero();
        mockMvc.perform(put(SAVED + "/not-a-uuid").session(session).with(csrf()))
                .andExpect(status().isBadRequest());
    }

    @Test void listingsThatLeaveDiscoveryStaySavedWithoutContent() throws Exception {
        Fixture fixture = sixCategories();
        UUID hidden = fixture.listings().get(0);
        UUID closed = fixture.listings().get(1);
        UUID lostEligibility = fixture.listings().get(3);
        UUID stillOpen = fixture.listings().get(5);
        User student = activeVerifiedUser("saved.closed@upr.edu", Role.STUDENT);
        MockHttpSession session = login(student, status().isOk());
        for (UUID id : List.of(hidden, closed, lostEligibility, stillOpen)) {
            mockMvc.perform(put(SAVED + "/" + id).session(session).with(csrf()))
                    .andExpect(status().isNoContent());
        }
        jdbc.update("UPDATE listings SET status = 'HIDDEN' WHERE id = ?", hidden);
        jdbc.update("UPDATE listings SET status = 'CLOSED' WHERE id = ?", closed);
        jdbc.update("UPDATE organizations SET approval_status = 'REJECTED' WHERE id = ?",
                fixture.company().getId());

        String body = mockMvc.perform(get(SAVED).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[?(@.available == true)].listingId").value(
                        org.hamcrest.Matchers.contains(stillOpen.toString())))
                .andExpect(jsonPath("$[?(@.available == false)].listingId").value(
                        org.hamcrest.Matchers.containsInAnyOrder(hidden.toString(), closed.toString(),
                                lostEligibility.toString())))
                // Only the available row carries listing content.
                .andExpect(jsonPath("$[?(@.listing)].listingId").value(
                        org.hamcrest.Matchers.contains(stillOpen.toString())))
                .andReturn().getResponse().getContentAsString();
        // Moderated or closed content is not revealed through the saved list.
        assertThat(body).doesNotContain("Saved job", "Saved internship", "Saved research")
                .contains("Saved capstone");
        mockMvc.perform(get("/api/listings/" + hidden + "/details").session(session))
                .andExpect(status().isNotFound());

        // A student can still clear them, and cannot re-save while they are unavailable.
        mockMvc.perform(delete(SAVED + "/" + hidden).session(session).with(csrf()))
                .andExpect(status().isNoContent());
        mockMvc.perform(put(SAVED + "/" + hidden).session(session).with(csrf()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(SAVED).session(session)).andExpect(jsonPath("$.length()").value(3));
    }

    @Test void newestSaveFirstWithBoundedPages() throws Exception {
        List<UUID> ids = sixCategories().listings();
        User student = activeVerifiedUser("saved.pages@upr.edu", Role.STUDENT);
        for (int i = 0; i < ids.size(); i++) {
            jdbc.update("INSERT INTO saved_listings (user_id, listing_id, saved_at) VALUES (?, ?, ?)",
                    student.getId(), ids.get(i), Timestamp.from(NOW.minusSeconds(60L * (ids.size() - i))));
        }
        MockHttpSession session = login(student, status().isOk());
        mockMvc.perform(get(SAVED + "?size=4").session(session))
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].listingId").value(ids.get(5).toString()))
                .andExpect(jsonPath("$[3].listingId").value(ids.get(2).toString()));
        mockMvc.perform(get(SAVED + "?size=4&page=1").session(session))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].listingId").value(ids.get(0).toString()));
        for (String query : List.of("size=0", "size=101", "page=-1", "page=10001")) {
            mockMvc.perform(get(SAVED + "?" + query).session(session))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test void studentsOnlySeeAndChangeTheirOwnSaves() throws Exception {
        UUID id = sixCategories().listings().getFirst();
        User first = activeVerifiedUser("saved.first@upr.edu", Role.STUDENT);
        User second = activeVerifiedUser("saved.second@upr.edu", Role.STUDENT);
        MockHttpSession firstSession = login(first, status().isOk());
        MockHttpSession secondSession = login(second, status().isOk());
        mockMvc.perform(put(SAVED + "/" + id).session(firstSession).with(csrf()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get(SAVED + "?userId=" + first.getId()).session(secondSession))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get(SAVED + "/" + id).session(secondSession))
                .andExpect(jsonPath("$.saved").value(false));
        mockMvc.perform(delete(SAVED + "/" + id + "?userId=" + first.getId())
                        .session(secondSession).with(csrf()))
                .andExpect(status().isNoContent());
        assertThat(savedRows(first)).isEqualTo(1);
        mockMvc.perform(get(SAVED).session(firstSession)).andExpect(jsonPath("$.length()").value(1));
    }

    @Test void anonymousNonStudentRevokedSuspendedAndCsrfLessRequestsAreDenied() throws Exception {
        Fixture fixture = sixCategories();
        UUID id = fixture.listings().getFirst();
        User student = activeVerifiedUser("saved.denied@upr.edu", Role.STUDENT);
        jdbc.update("INSERT INTO saved_listings (user_id, listing_id) VALUES (?, ?)", student.getId(), id);
        MockHttpSession studentSession = login(student, status().isOk());

        for (MockHttpServletRequestBuilder request : requests(id)) {
            mockMvc.perform(request).andExpect(status().isUnauthorized());
        }
        // An office publisher, a company representative and a UPRM user without the Student role.
        User representative = fixture.representative();
        User roleless = activeVerifiedUser("saved.roleless@upr.edu");
        for (User other : List.of(fixture.office(), representative, roleless)) {
            MockHttpSession session = login(other, status().isOk());
            for (MockHttpServletRequestBuilder request : requests(id)) {
                mockMvc.perform(request.session(session)).andExpect(status().isForbidden());
            }
        }
        // State-changing requests need the CSRF token even for a valid student session.
        mockMvc.perform(put(SAVED + "/" + id).session(studentSession)).andExpect(status().isForbidden());
        mockMvc.perform(delete(SAVED + "/" + id).session(studentSession)).andExpect(status().isForbidden());

        roleAssignmentRepository.deleteAll(roleAssignmentRepository.findByUserId(student.getId()));
        for (MockHttpServletRequestBuilder request : requests(id)) {
            mockMvc.perform(request.session(studentSession)).andExpect(status().isForbidden());
        }
        assign(student, Role.STUDENT, null);
        student.setStatus(UserStatus.SUSPENDED);
        userRepository.saveAndFlush(student);
        for (MockHttpServletRequestBuilder request : requests(id)) {
            mockMvc.perform(request.session(studentSession)).andExpect(status().isForbidden());
        }
        assertThat(savedRows(student)).isEqualTo(1);
    }

    private static List<MockHttpServletRequestBuilder> requests(UUID id) {
        return List.of(get(SAVED), get(SAVED + "/" + id),
                put(SAVED + "/" + id).with(csrf()), delete(SAVED + "/" + id).with(csrf()));
    }

    private int savedRows(User user) {
        return jdbc.queryForObject("SELECT count(*) FROM saved_listings WHERE user_id = ?",
                Integer.class, user.getId());
    }

    private User external(String email) {
        User user = new User(email, passwordEncoder.encode(TEST_PASSWORD), AccountType.EXTERNAL_ORGANIZATION);
        user.setEmailVerified(true);
        return userRepository.save(user);
    }

    private UUID add(User publisher, UUID org, UUID team, String title, String category,
                     String label, String state, String closes) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO listings (id,publisher_user_id,organization_id,capstone_team_id,title,summary,"
                        + "opportunity_type,tags,trust_label,status,posted_at,closes_at) VALUES (?,?,?,?,?,"
                        + "'Synthetic summary',?,'{synthetic}',?,?,?,?)",
                id, publisher.getId(), org, team, title, category, label, state,
                "DRAFT".equals(state) ? null : Timestamp.from(POSTED), Timestamp.from(Instant.parse(closes)));
        return id;
    }
}
