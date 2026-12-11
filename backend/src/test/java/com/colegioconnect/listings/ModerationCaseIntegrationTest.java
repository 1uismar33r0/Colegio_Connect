package com.colegioconnect.listings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

import com.colegioconnect.TestcontainersConfiguration;
import com.colegioconnect.organizations.entity.Role;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = "app.listings.close-cron=-")
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ListingLifecycleFixtures.FixedTime.class})
class ModerationCaseIntegrationTest extends ListingLifecycleFixtures {
    static final String CASE = "/api/admin/listings/{id}/moderation";
    static final String ACCOUNT = "/api/admin/accounts/{id}/restrictions";
    @Autowired ModerationCaseService cases;
    @Autowired ListingReportService reports;

    @Test
    void manualDecisionRequiresTheReviewedReportSetAndClearResolvesThatHold() {
        var publisher = student();
        var moderator = activeVerifiedUser("review@upr.edu", Role.MODERATOR);
        UUID id = listing(publisher, "PUBLISHED", "CAPSTONE", FUTURE);
        reports.receive(activeVerifiedUser("one@upr.edu").getId(), id, "One");
        var firstView = cases.read(id);
        reports.receive(activeVerifiedUser("two@upr.edu").getId(), id, "Two");
        expectStatus(org.springframework.http.HttpStatus.CONFLICT,
                () -> cases.decide(moderator.getId(), id, ListingModeration.HIDE, firstView.revision()));
        assertThat(visible()).contains(id);
        cases.decide(moderator.getId(), id, ListingModeration.HIDE, cases.read(id).revision());
        var held = cases.read(id);
        assertThat(held.reports()).hasSize(2).allMatch(ModerationCaseService.ReportReason::contributedToHold);
        cases.decide(moderator.getId(), id, ListingModeration.CLEAR, held.revision());
        assertThat(visible()).contains(id);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM listing_reports WHERE listing_id=? AND status='CLEARED'",
                Integer.class, id)).isEqualTo(2);
    }

    @Test
    void suspensionRollsBackIfItsAuditCannotCommit() throws Exception {
        var member = student();
        var mod = login(activeVerifiedUser("review@upr.edu", Role.MODERATOR), status().isOk());
        jdbc.execute("ALTER TABLE audit_log ADD CONSTRAINT synthetic_failure CHECK (action <> 'ACCOUNT_SUSPENDED')");
        try {
            mockMvc.perform(post(ACCOUNT, member.id()).session(mod).with(csrf()).contentType("application/json")
                    .content("{\"action\":\"SUSPEND\"}")).andExpect(status().is5xxServerError());
            assertThat(jdbc.queryForObject("SELECT status FROM users WHERE id=?", String.class, member.id()))
                    .isEqualTo("ACTIVE");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE target_id=?", Integer.class, member.id()))
                    .isZero();
        } finally {
            jdbc.execute("ALTER TABLE audit_log DROP CONSTRAINT synthetic_failure");
        }
    }

    @Test
    void queueOpensPendingCaseAndRejectsAStaleDecision() throws Exception {
        var owner = student();
        var moderator = activeVerifiedUser("moderator@upr.edu", Role.MODERATOR);
        var session = login(moderator, status().isOk());
        UUID id = listing(owner, "IN_REVIEW", "CAPSTONE", FUTURE);
        mockMvc.perform(get("/api/admin/review-queue").session(session))
                .andExpect(jsonPath("$.items[0].reason").value("PENDING_LISTING"))
                .andExpect(jsonPath("$.stats.awaitingReview").value(1));
        mockMvc.perform(get("/api/admin/review-queue?reportedOnly=true").session(session))
                .andExpect(jsonPath("$.items").isEmpty());
        var read = mockMvc.perform(get(CASE, id).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.summary").value("Synthetic summary")).andReturn().getResponse();
        String revision = new JsonMapper().readTree(read.getContentAsString()).get("revision").asString();
        String body = "{\"action\":\"APPROVE\",\"revision\":\"" + revision + "\"}";
        mockMvc.perform(post(CASE, id).session(session).contentType("application/json").content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(CASE, id).session(session).with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PUBLISHED"));
        mockMvc.perform(post(CASE, id).session(session).with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE target_id=?", Integer.class, id)).isOne();
    }

    @Test
    void outsidersCannotReadReportsOrChangeAccountsAndSuspensionBlocksExistingSession() throws Exception {
        var member = student();
        var memberSession = login(member.user(), status().isOk());
        var moderator = activeVerifiedUser("mod@upr.edu", Role.MODERATOR);
        var modSession = login(moderator, status().isOk());
        UUID id = listing(member, "IN_REVIEW", "CAPSTONE", FUTURE);
        mockMvc.perform(get(CASE, id)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(CASE, id).session(memberSession)).andExpect(status().isForbidden());
        mockMvc.perform(post(CASE, id).session(memberSession).with(csrf()).contentType("application/json")
                .content("{\"action\":\"REJECT\",\"revision\":\"old\"}")).andExpect(status().isForbidden());
        String body = "{\"action\":\"SUSPEND\"}";
        mockMvc.perform(post(ACCOUNT, member.id()).session(memberSession).with(csrf())
                .contentType("application/json").content(body)).andExpect(status().isForbidden());
        mockMvc.perform(post(ACCOUNT, moderator.getId()).session(modSession).with(csrf())
                .contentType("application/json").content(body)).andExpect(status().isBadRequest());
        mockMvc.perform(post(ACCOUNT, member.id()).session(modSession).with(csrf())
                .contentType("application/json").content(body)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));
        mockMvc.perform(get("/api/auth/me").session(memberSession)).andExpect(status().isForbidden());
        login(member.user(), status().isForbidden());
        mockMvc.perform(post(ACCOUNT, member.id()).session(modSession).with(csrf())
                .contentType("application/json").content(body)).andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE actor_id=? AND target_id=? AND action='ACCOUNT_SUSPENDED'",
                Integer.class, moderator.getId(), member.id())).isOne();
    }
}
