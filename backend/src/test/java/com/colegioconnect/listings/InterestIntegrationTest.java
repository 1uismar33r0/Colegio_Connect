package com.colegioconnect.listings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import com.colegioconnect.TestcontainersConfiguration;
import com.colegioconnect.notifications.FakeEmailSender;
import com.colegioconnect.organizations.entity.ApprovalStatus;
import com.colegioconnect.organizations.entity.Role;

@SpringBootTest(properties={"app.listings.close-cron=-","app.mail.provider=fake"})
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ListingLifecycleFixtures.FixedTime.class})
class InterestIntegrationTest extends ListingLifecycleFixtures {
    @Autowired InterestService interests;
    @Autowired TeamPublishing teams;
    @Autowired FakeEmailSender mail;
    private Publisher owner, sponsor;
    private UUID project, org;

    @BeforeEach void setupProject() {
        mail.clear();
        owner = student();
        sponsor = company(ApprovalStatus.APPROVED);
        org = sponsor.org().getId();
        project = listing(owner, "PUBLISHED", "CAPSTONE", FUTURE);
    }

    private UUID submit(UUID listing) {
        return interests.send(sponsor.id(), org, listing, "Weekly mentoring");
    }

    @Test void privateUntilConsentAndMembershipIsLive() throws Exception {
        var peer = activeVerifiedUser("peer@upr.edu", Role.STUDENT);
        var outsider = activeVerifiedUser("outsider@upr.edu", Role.STUDENT);
        teams.invite(owner.id(), owner.team(), peer.getEmail());
        teams.invite(owner.id(), owner.team(), outsider.getEmail());
        teams.accept(peer.getId(), owner.team(), "PrivateAlias");
        var id = submit(project);
        assertThat(mail.getSentMessages()).extracting(m -> m.to())
                .containsExactlyInAnyOrder(owner.user().getEmail(), peer.getEmail());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE action='INTEREST_SENT' AND target_id=? AND actor_id=?",
                Integer.class,id,sponsor.id())).isOne();
        assertThat(interests.incoming(owner.id(),0)).hasSize(1);
        assertThat(interests.incoming(peer.getId(),0)).hasSize(1);
        assertThat(interests.incoming(outsider.getId(),0)).isEmpty();
        teams.leave(peer.getId(),owner.team());
        assertThat(interests.incoming(peer.getId(),0)).isEmpty();
        var session = login(sponsor.user(),status().isOk());
        var response = mockMvc.perform(get("/api/company/interests").param("organizationId",org.toString()).session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var row = new ObjectMapper().readTree(response).get(0);
        assertThat(row.propertyNames()).containsExactlyInAnyOrder("id","company","project","support","status","submittedAt");
        assertThat(row.get("status").asString()).isEqualTo("PENDING");
        assertThat(response).doesNotContain("@", "PrivateAlias", owner.team().toString(), owner.id().toString(), peer.getId().toString());
        jdbc.update("UPDATE listings SET status='HIDDEN' WHERE id=?",project);
        assertThat(interests.sent(sponsor.id(),org,0).getFirst().project()).isNull();
        assertThat(interests.incoming(owner.id(),0).getFirst().project()).isNull();
        jdbc.update("DELETE FROM role_assignments WHERE user_id=?",sponsor.id());
        mockMvc.perform(get("/api/company/interests").param("organizationId",org.toString()).session(session))
                .andExpect(status().isForbidden());
    }

    // #52 precondition: a sender cannot use creation to decide or authorize any disclosure.
    @Test void offerCannotSupplyAcceptanceOrConsentForAnotherPerson() throws Exception {
        var member = activeVerifiedUser("member@upr.edu", Role.STUDENT);
        teams.invite(owner.id(), owner.team(), member.getEmail());
        teams.accept(member.getId(), owner.team(), "PrivateAlias");
        var company = login(sponsor.user(), status().isOk());
        String body = """
                {"organizationId":"%s","projectId":"%s","support":"Lab access","status":"ACCEPTED",
                 "decision":"ACCEPT","shareContact":true,"userId":"%s","email":"spoof@example.org"}
                """.formatted(org,project,member.getId());
        var result = mockMvc.perform(post("/api/company/interests").session(company).with(csrf())
                .contentType("application/json").content(body)).andReturn().getResponse();
        assertThat(result.getStatus()).isIn(400,201);
        if (result.getStatus() == 400) {
            assertThat(interests.incoming(member.getId(),0)).isEmpty();
            submit(project);
        }
        assertThat(jdbc.queryForObject("SELECT status FROM interest_requests WHERE listing_id=?",String.class,project))
                .isEqualTo("PENDING");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE action='SPONSORSHIP_ACCEPTED'",Integer.class))
                .isZero();
        for (var user : java.util.List.of(member,owner.user(),sponsor.user())) {
            var request = user == sponsor.user()
                    ? get("/api/company/interests").param("organizationId",org.toString())
                    : get("/api/student/interests");
            var json = mockMvc.perform(request.with(authentication(authenticationFor(user))))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            var rows = new ObjectMapper().readTree(json);
            assertThat(rows.size()).isOne();
            assertThat(rows.get(0).propertyNames()).containsExactlyInAnyOrder(
                    "id","company","project","support","status","submittedAt");
            assertThat(json).doesNotContain("@","PrivateAlias",owner.team().toString(),
                    member.getId().toString(),owner.id().toString(),sponsor.id().toString());
        }
        assertThat(mail.getSentMessages()).allSatisfy(message ->
                assertThat(message.body()).doesNotContain("@","PrivateAlias","Lab access"));
    }

    @Test void authorizationAndUnavailableListings() {
        var other = companyMember("second@example.org",organization("Other",com.colegioconnect.organizations.entity.OrgType.EXTERNAL_COMPANY,ApprovalStatus.APPROVED));
        expectStatus(FORBIDDEN, () -> interests.send(other.id(),org,project,"Offer"));
        expectStatus(FORBIDDEN, () -> interests.sent(other.id(),org,0));
        expectStatus(FORBIDDEN, () -> interests.send(owner.id(),org,project,"Offer"));
        expectStatus(FORBIDDEN, () -> interests.incoming(sponsor.id(),0));
        expectStatus(NOT_FOUND, () -> submit(listing(sponsor,"PUBLISHED","CAPSTONE",FUTURE)));
        expectStatus(NOT_FOUND, () -> submit(listing(owner,"PUBLISHED","CAPSTONE",PAST)));
        for (String state : new String[]{"DRAFT","IN_REVIEW","HIDDEN","CLOSED","REMOVED"})
            expectStatus(NOT_FOUND, () -> submit(listing(owner,state,"CAPSTONE",FUTURE)));
        jdbc.update("UPDATE organizations SET approval_status='PENDING' WHERE id=?",org);
        expectStatus(FORBIDDEN, () -> submit(project));
        jdbc.update("UPDATE organizations SET approval_status='APPROVED' WHERE id=?",org);
        jdbc.update("UPDATE users SET status='SUSPENDED' WHERE id=?",sponsor.id());
        expectStatus(FORBIDDEN, () -> submit(project));
        jdbc.update("UPDATE users SET status='ACTIVE' WHERE id=?",sponsor.id());
        jdbc.update("UPDATE users SET status='SUSPENDED' WHERE id=?",owner.id());
        expectStatus(NOT_FOUND, () -> submit(project));
        jdbc.update("UPDATE users SET status='ACTIVE' WHERE id=?",owner.id());
        jdbc.update("DELETE FROM role_assignments WHERE user_id=?",owner.id());
        expectStatus(NOT_FOUND, () -> submit(project));
        expectStatus(FORBIDDEN, () -> interests.incoming(owner.id(),0));
        assertThat(mail.getSentMessages()).isEmpty();
    }

    @Test void duplicateRaceAndRollingOrganizationQuota() {
        var colleague = companyMember("colleague@example.org",sponsor.org());
        var first = CompletableFuture.supplyAsync(() -> attempt(sponsor.id()));
        var second = CompletableFuture.supplyAsync(() -> attempt(colleague.id()));
        assertThat(java.util.List.of(first.join(),second.join())).containsExactlyInAnyOrder(201,409);
        assertThat(mail.getSentMessages()).hasSize(1);
        for (int i=0;i<4;i++) submit(listing(owner,"PUBLISHED","CAPSTONE",FUTURE));
        var another = listing(owner,"PUBLISHED","CAPSTONE",FUTURE);
        expectStatus(TOO_MANY_REQUESTS, () -> interests.send(colleague.id(),org,another,"Offer"));
        assertThat(mail.getSentMessages()).hasSize(5);
    }

    @Test void dailyLimitSurvivesHourBoundaryAndExpires() {
        for (int hour=0;hour<4;hour++) {
            for (int i=0;i<5;i++) submit(listing(owner,"PUBLISHED","CAPSTONE",FUTURE));
            jdbc.update("UPDATE interest_requests SET submitted_at=submitted_at-interval '1 hour'");
        }
        expectStatus(TOO_MANY_REQUESTS, () -> submit(project));
        jdbc.update("UPDATE interest_requests SET submitted_at=submitted_at-interval '24 hours'");
        submit(project);
        assertThat(interests.sent(sponsor.id(), org, 0)).hasSize(20);
        assertThat(interests.sent(sponsor.id(), org, 1)).hasSize(1);
    }

    @Test void revokedAndSuspendedMembersCannotReadOrReceiveNewRequests() {
        var revoked = activeVerifiedUser("revoked@upr.edu", Role.STUDENT);
        var suspended = activeVerifiedUser("suspended@upr.edu", Role.STUDENT);
        for (var user : java.util.List.of(revoked, suspended)) {
            teams.invite(owner.id(), owner.team(), user.getEmail());
            teams.accept(user.getId(), owner.team(), "Student");
        }
        jdbc.update("DELETE FROM role_assignments WHERE user_id=?",revoked.getId());
        jdbc.update("UPDATE users SET status='SUSPENDED' WHERE id=?",suspended.getId());
        submit(project);
        assertThat(mail.getSentMessages()).extracting(m -> m.to()).containsExactly(owner.user().getEmail());
        expectStatus(FORBIDDEN, () -> interests.incoming(revoked.getId(),0));
        expectStatus(FORBIDDEN, () -> interests.incoming(suspended.getId(),0));
    }

    private int attempt(UUID actor) {
        try {
            interests.send(actor,org,project,"Mentorship");
            return 201;
        } catch (ResponseStatusException e) {
            return e.getStatusCode().value();
        }
    }

    @Test void deliveryFailureDoesNotLoseRequestOrStopOtherRecipients() {
        var peer = activeVerifiedUser("peer@upr.edu", Role.STUDENT);
        teams.invite(owner.id(),owner.team(),peer.getEmail());
        teams.accept(peer.getId(),owner.team(),"Member");
        mail.failNext(new IllegalStateException("offline"));
        submit(project);
        assertThat(mail.getSentMessages()).hasSize(1);
        assertThat(interests.incoming(peer.getId(),0)).hasSize(1);
        expectStatus(CONFLICT, () -> submit(project));
    }

    @Test void authenticationCsrfAndSupportAreRequired() throws Exception {
        String path = "/api/company/interests";
        mockMvc.perform(get("/api/student/interests")).andExpect(status().isUnauthorized());
        var auth = authentication(authenticationFor(sponsor.user()));
        mockMvc.perform(post(path).with(auth)).andExpect(status().isForbidden());
        for (String support : new String[]{"  ","contact@example.org","787-555-1234"}) {
            String body = """
                    {"organizationId":"%s","projectId":"%s","support":"%s"}
                    """.formatted(org,project,support);
            mockMvc.perform(post(path).with(auth).with(csrf()).contentType("application/json").content(body))
                    .andExpect(status().isBadRequest());
        }
        assertThat(interests.sent(sponsor.id(),org,0)).isEmpty();
    }
}
