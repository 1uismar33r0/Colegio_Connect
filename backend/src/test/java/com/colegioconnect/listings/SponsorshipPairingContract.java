package com.colegioconnect.listings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.concurrent.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import com.colegioconnect.TestcontainersConfiguration;

// Run explicitly with -Dtest=SponsorshipPairingContract during human pairing.
// These proposed HTTP routes are not published. A missing handler cannot satisfy a denial test.
@SpringBootTest(properties={"app.listings.close-cron=-","app.mail.provider=fake"})
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ListingLifecycleFixtures.FixedTime.class})
class SponsorshipPairingContract extends SponsorshipFixtures {
    @BeforeEach void clearIntakeNotices() { mail.clear(); }

    private int decide(MockHttpSession session,String action) throws Exception {
        String payload = action.equals("ACCEPT")
                ? """
                  {"decision":"ACCEPT","expectedRevision":0,"ownFields":["EMAIL"]}
                  """
                : """
                  {"decision":"DECLINE","expectedRevision":0}
                  """;
        var result = mockMvc.perform(post("/api/student/interests/{id}/decision",request)
                .session(session).with(csrf()).contentType("application/json").content(payload)).andReturn();
        if (result.getResponse().getStatus() != 401 && result.getResponse().getStatus() != 403)
            assertThat(result.getHandler()).isInstanceOf(org.springframework.web.method.HandlerMethod.class);
        assertThat(result.getResponse().getContentAsString()).doesNotContain("@","MemberAlias");
        return result.getResponse().getStatus();
    }

    private void noContact(MockHttpSession session) throws Exception {
        var result = mockMvc.perform(get("/api/company/interests/{id}/contacts",request).session(session)).andReturn();
        assertThat(result.getHandler()).isInstanceOf(org.springframework.web.method.HandlerMethod.class);
        assertThat(result.getResponse().getStatus()).isIn(204,403,404);
        assertThat(result.getResponse().getContentAsString()).doesNotContain("@","MemberAlias","email","phone");
    }

    @Test void pendingAndDeclinedExposeNothing() throws Exception {
        var company = login(sponsor.user(),status().isOk());
        noContact(company);
        assertThat(decide(login(peer,status().isOk()),"DECLINE")).isEqualTo(204);
        assertThat(requestState()).isEqualTo("DECLINED");
        noContact(company);
        assertThat(mail.getSentMessages()).isNotEmpty();
    }

    @Test void pendingInviteRemovedMemberAndOutsidersCannotDecide() throws Exception {
        var removed = login(peer,status().isOk());
        teams.leave(peer.getId(),owner.team());
        for (var session : List.of(removed,login(invited,status().isOk()),login(unrelated,status().isOk()),
                login(sponsor.user(),status().isOk()))) {
            for (String action : List.of("ACCEPT","DECLINE"))
                assertThat(decide(session,action)).isIn(403,404);
        }
        assertThat(requestState()).isEqualTo("PENDING");
        assertThat(mail.getSentMessages()).isEmpty();
    }

    @Test void existingSessionsCannotBypassEligibilityChanges() throws Exception {
        var session = login(peer,status().isOk());
        jdbc.update("UPDATE users SET status='SUSPENDED' WHERE id=?",peer.getId());
        assertThat(decide(session,"ACCEPT")).isIn(401,403,404);
        jdbc.update("UPDATE users SET status='ACTIVE' WHERE id=?",peer.getId());
        jdbc.update("DELETE FROM role_assignments WHERE user_id=?",peer.getId());
        assertThat(decide(session,"DECLINE")).isIn(403,404);
        jdbc.update("UPDATE organizations SET approval_status='REJECTED' WHERE id=?",sponsor.org().getId());
        assertThat(decide(login(owner.user(),status().isOk()),"ACCEPT")).isIn(403,404,409);
        assertThat(requestState()).isEqualTo("PENDING");
        assertThat(mail.getSentMessages()).isEmpty();
    }

    @Test void foreignCompanyCannotConsentOrRetrieveContacts() throws Exception {
        var other = companyMember("other@example.org",organization("Another sponsor",
                com.colegioconnect.organizations.entity.OrgType.EXTERNAL_COMPANY,
                com.colegioconnect.organizations.entity.ApprovalStatus.APPROVED));
        var session = login(other.user(),status().isOk());
        var result = mockMvc.perform(post("/api/company/interests/{id}/consent",request).session(session)
                .with(csrf()).contentType("application/json").content("""
                        {"expectedRevision":0,"ownFields":["EMAIL"]}
                        """)).andReturn();
        assertThat(result.getHandler()).isInstanceOf(org.springframework.web.method.HandlerMethod.class);
        assertThat(result.getResponse().getStatus()).isIn(403,404);
        noContact(session);
        assertThat(requestState()).isEqualTo("PENDING");
        assertThat(mail.getSentMessages()).isEmpty();
    }

    @Test void simultaneousOppositeDecisionsCommitOnce() throws Exception {
        var ownerSession = login(owner.user(),status().isOk());
        var memberSession = login(peer,status().isOk());
        var start = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var accept = pool.submit(() -> { start.await(5,TimeUnit.SECONDS); return decide(ownerSession,"ACCEPT"); });
            var decline = pool.submit(() -> { start.await(5,TimeUnit.SECONDS); return decide(memberSession,"DECLINE"); });
            int a = accept.get(15,TimeUnit.SECONDS);
            int d = decline.get(15,TimeUnit.SECONDS);
            assertThat(List.of(a,d)).containsExactlyInAnyOrder(204,409);
            assertThat(requestState()).isEqualTo(a == 204 ? "ACCEPTED" : "DECLINED");
            assertThat(decide(memberSession,"DECLINE")).isEqualTo(409);
            var events = jdbc.queryForList("""
                    SELECT actor_id FROM audit_log WHERE target_id=? AND target_type='SPONSORSHIP_REQUEST'
                    AND action IN ('SPONSORSHIP_ACCEPTED','SPONSORSHIP_DECLINED')
                    """, java.util.UUID.class, request);
            assertThat(events).containsExactly(a == 204 ? owner.id() : peer.getId());
            assertThat(mail.getSentMessages()).isNotEmpty().allSatisfy(m ->
                    assertThat(m.body()).doesNotContain("@","MemberAlias"));
        }
    }
}
