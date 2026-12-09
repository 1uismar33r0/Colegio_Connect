package com.colegioconnect.listings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.ResultActions;

import com.colegioconnect.TestcontainersConfiguration;
import com.colegioconnect.organizations.entity.Role;
import com.colegioconnect.organizations.entity.ApprovalStatus;

@SpringBootTest(properties = "app.listings.close-cron=-")
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ListingLifecycleFixtures.FixedTime.class})
class ListingReportIntegrationTest extends ListingLifecycleFixtures {
    private static final String URL = "/api/listings/{id}/reports";

    private ResultActions report(UUID id, MockHttpSession session, String reason) throws Exception {
        return mockMvc.perform(post(URL, id).session(session).with(csrf()).contentType("application/json")
                .content("{\"reason\":\"" + reason + "\"}"));
    }

    @Test
    void thirdIndependentReportHidesImmediatelyAndClearStartsAFreshCount() throws Exception {
        var owner = company(ApprovalStatus.APPROVED);
        var mod = activeVerifiedUser("mod@upr.edu", Role.MODERATOR);
        UUID id = approveNewListing(owner, mod.getId());
        approveNewListing(owner, mod.getId());
        approveNewListing(owner, mod.getId());
        report(id, login(owner.user(), status().isOk()), "Publisher concern").andExpect(status().isNoContent());
        var first = activeVerifiedUser("first@upr.edu");
        var firstSession = login(first, status().isOk());
        report(id, firstSession, "First").andExpect(status().isNoContent());
        jdbc.update("UPDATE listing_reports SET received_at = received_at - interval '1 year' WHERE reporter_user_id=?",
                first.getId());
        report(id, firstSession, "Retry").andExpect(status().isNoContent());
        jdbc.update("UPDATE users SET email_verified=false WHERE id=?", first.getId());
        report(id, reporter("second"), "Second").andExpect(status().isNoContent());
        assertThat(state(id)).isEqualTo("PUBLISHED");
        assertThat(visible()).contains(id);
        var third = reporter("third");
        report(id, third, "Third").andExpect(status().isNoContent());
        assertThat(state(id)).isEqualTo("HIDDEN");
        assertThat(visible()).doesNotContain(id);
        report(id, third, "Retry while hidden").andExpect(status().isNoContent());
        UUID trigger = jdbc.queryForObject("SELECT id FROM listing_reports WHERE listing_id=? AND detail='Third'",
                UUID.class, id);
        mockMvc.perform(get("/api/admin/audit-events").session(login(mod, status().isOk())))
                .andExpect(jsonPath("$.items[0].actorKind").value("SYSTEM"))
                .andExpect(jsonPath("$.items[0].actorId").isEmpty())
                .andExpect(jsonPath("$.items[0].action").value("LISTING_AUTO_HIDDEN"))
                .andExpect(jsonPath("$.items[0].targetType").value("LISTING"))
                .andExpect(jsonPath("$.items[0].targetId").value(id.toString()))
                .andExpect(jsonPath("$.items[0].occurredAt").isNotEmpty())
                .andExpect(jsonPath("$.items[0].reportCause.triggeringReportId").value(trigger.toString()))
                .andExpect(jsonPath("$.items[0].reportCause.qualifyingCount").value(3))
                .andExpect(jsonPath("$.items[0].reportCause.threshold").value(3))
                .andExpect(jsonPath("$.items[0].reportCause.policyVersion").value(1));
        assertThat(lifecycle.submit(owner.id(), listing(owner, "DRAFT", "JOB", FUTURE)))
                .isEqualTo(ListingStatus.PUBLISHED);
        jdbc.execute("ALTER TABLE audit_log ADD CONSTRAINT synthetic_clear_failure CHECK (action <> 'LISTING_CLEARED')");
        try {
            assertThatThrownBy(() -> lifecycle.moderate(mod.getId(), id, ListingModeration.CLEAR))
                    .hasRootCauseInstanceOf(java.sql.SQLException.class);
            assertThat(state(id)).isEqualTo("HIDDEN");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM listing_reports WHERE listing_id=? AND status='CLEARED'",
                    Integer.class, id)).isZero();
        } finally {
            jdbc.execute("ALTER TABLE audit_log DROP CONSTRAINT synthetic_clear_failure");
        }
        lifecycle.moderate(mod.getId(), id, ListingModeration.CLEAR);
        assertThat(visible()).contains(id);
        assertThat(jdbc.queryForList("SELECT detail FROM listing_reports WHERE listing_id=? AND status='OPEN'",
                String.class, id)).containsExactly("Publisher concern");
        report(id, third, "Retry after clearance").andExpect(status().isNoContent());
        report(id, reporter("fourth"), "Fresh one").andExpect(status().isNoContent());
        report(id, reporter("fifth"), "Fresh two").andExpect(status().isNoContent());
        assertThat(visible()).contains(id);
        report(id, reporter("sixth"), "Fresh three").andExpect(status().isNoContent());
        assertThat(autoHides(id)).isEqualTo(2);
        lifecycle.moderate(mod.getId(), id, ListingModeration.REMOVE);
        assertThat(jdbc.queryForObject("SELECT listing_review_required FROM users WHERE id=?", Boolean.class, owner.id())).isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM company_listing_credits WHERE organization_id=?",
                Integer.class, owner.org().getId())).isZero();
    }

    private MockHttpSession reporter(String name) throws Exception {
        return login(activeVerifiedUser(name + "@upr.edu"), status().isOk());
    }

    private int autoHides(UUID id) {
        return jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE action='LISTING_AUTO_HIDDEN' AND target_id=?",
                Integer.class, id);
    }

    @Test
    void simultaneousThirdAndFourthReportsProduceOneDecision() throws Exception {
        UUID id = listing(student(), "PUBLISHED", "CAPSTONE", FUTURE);
        report(id, reporter("one"), "One").andExpect(status().isNoContent());
        report(id, reporter("two"), "Two").andExpect(status().isNoContent());
        var third = reporter("three");
        var fourth = reporter("four");
        var start = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var contender = pool.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return report(id, third, "Three").andReturn().getResponse().getStatus();
            });
            start.await(10, TimeUnit.SECONDS);
            int other = report(id, fourth, "Four").andReturn().getResponse().getStatus();
            assertThat(List.of(other, contender.get(10, TimeUnit.SECONDS))).containsExactlyInAnyOrder(204, 404);
        }
        assertThat(autoHides(id)).isOne();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM listing_reports WHERE listing_id=?", Integer.class, id))
                .isEqualTo(3);
        assertThat(visible()).doesNotContain(id);
    }

    @Test
    void failedSystemAuditRollsBackTriggerReportAndHide() throws Exception {
        UUID id = listing(office(), "PUBLISHED", "JOB", FUTURE);
        report(id, reporter("one"), "One").andExpect(status().isNoContent());
        report(id, reporter("two"), "Two").andExpect(status().isNoContent());
        var third = reporter("three");
        jdbc.execute("ALTER TABLE audit_log ADD CONSTRAINT synthetic_auto_hide_failure CHECK (action <> 'LISTING_AUTO_HIDDEN')");
        try {
            report(id, third, "Three").andExpect(status().isInternalServerError());
            assertThat(visible()).contains(id);
            assertThat(state(id)).isEqualTo("PUBLISHED");
            assertThat(autoHides(id)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM listing_reports WHERE listing_id=?", Integer.class, id))
                    .isEqualTo(2);
        } finally {
            jdbc.execute("ALTER TABLE audit_log DROP CONSTRAINT synthetic_auto_hide_failure");
        }
        report(id, third, "Three").andExpect(status().isNoContent());
        assertThat(autoHides(id)).isOne();
        assertThat(visible()).doesNotContain(id);
    }

    @Test
    void retryPreservesOriginalReportEvenAfterModeratorClearsIt() throws Exception {
        UUID id = listing(student(), "PUBLISHED", "CAPSTONE", FUTURE);
        var reporter = activeVerifiedUser("reporter@upr.edu");
        var session = login(reporter, status().isOk());
        report(id, session, "  Misleading requirements  ").andExpect(status().isNoContent());
        report(id, session, "Replacement").andExpect(status().isNoContent());
        var mod = activeVerifiedUser("mod@upr.edu", Role.MODERATOR);
        var queue = mockMvc.perform(get("/api/admin/review-queue?reportedOnly=true")
                        .session(login(mod, status().isOk())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(id.toString()))
                .andExpect(jsonPath("$.items[0].sourceLabel").value("Verified student project"))
                .andExpect(jsonPath("$.stats.reportedListings").value(1)).andReturn().getResponse();
        assertThat(queue.getContentAsString()).doesNotContain("Misleading", reporter.getEmail(), reporter.getId().toString());
        assertThat(visible()).contains(id);
        assertThat(auditEventRepository.count()).isZero();
        lifecycle.moderate(mod.getId(), id, ListingModeration.HIDE);
        jdbc.update("UPDATE listing_reports SET status='CLEARED' WHERE listing_id=?", id);
        report(id, session, "Retry after hiding").andExpect(status().isNoContent());
        assertThat(jdbc.queryForList("SELECT detail FROM listing_reports WHERE listing_id=? AND status='CLEARED'",
                String.class, id)).containsExactly("Misleading requirements");
    }

    @Test
    void simultaneousRetriesAndAnotherReporterCreateTwoReportsForOneQueueItem() throws Exception {
        UUID id = listing(office(), "PUBLISHED", "JOB", FUTURE);
        var one = login(activeVerifiedUser("one@upr.edu"), status().isOk());
        var two = login(activeVerifiedUser("two@upr.edu"), status().isOk());
        var start = new CyclicBarrier(3);
        try (var pool = Executors.newFixedThreadPool(3)) {
            Callable<Integer> same = () -> {
                start.await(10, TimeUnit.SECONDS);
                return report(id, one, "Synthetic reason").andReturn().getResponse().getStatus();
            };
            var a = pool.submit(same);
            var b = pool.submit(same);
            start.await(10, TimeUnit.SECONDS);
            report(id, two, "Other reason").andExpect(status().isNoContent());
            assertThat(a.get(10, TimeUnit.SECONDS)).isEqualTo(204);
            assertThat(b.get(10, TimeUnit.SECONDS)).isEqualTo(204);
        }
        assertThat(jdbc.queryForList("SELECT reporter_user_id FROM listing_reports WHERE listing_id=?",
                UUID.class, id)).hasSize(2).doesNotHaveDuplicates();
        var mod = activeVerifiedUser("mod@upr.edu", Role.MODERATOR);
        mockMvc.perform(get("/api/admin/review-queue").session(login(mod, status().isOk())))
                .andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.stats.reportedListings").value(1));
    }

    @Test
    void intakeValidatesReasonVisibilityAndCurrentAccount() throws Exception {
        var owner = office();
        UUID id = listing(owner, "PUBLISHED", "JOB", FUTURE);
        var reporter = activeVerifiedUser("user@upr.edu");
        var session = login(reporter, status().isOk());
        mockMvc.perform(post(URL,id).with(csrf())).andExpect(status().isUnauthorized());
        mockMvc.perform(post(URL,id).session(session)).andExpect(status().isForbidden());
        report(id, session, "   ").andExpect(status().isBadRequest());
        report(id, session, "a".repeat(501)).andExpect(status().isBadRequest());
        jdbc.update("UPDATE users SET email_verified=FALSE WHERE id=?", reporter.getId());
        report(id, session, "Synthetic").andExpect(status().isForbidden());
        jdbc.update("UPDATE users SET email_verified=TRUE WHERE id=?", reporter.getId());
        for (UUID unavailable : new UUID[]{UUID.randomUUID(), listing(owner,"DRAFT","JOB",FUTURE),
                listing(owner,"PUBLISHED","JOB",NOW)}) {
            report(unavailable, session, "Synthetic").andExpect(status().isNotFound());
        }
        jdbc.update("DELETE FROM role_assignments WHERE user_id=?", owner.id());
        report(id, session, "Synthetic").andExpect(status().isNotFound());
        jdbc.update("UPDATE users SET status='SUSPENDED' WHERE id=?", reporter.getId());
        report(id, session, "Synthetic").andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM listing_reports", Integer.class)).isZero();
    }
}
