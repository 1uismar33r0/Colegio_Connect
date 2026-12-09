package com.colegioconnect.listings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
