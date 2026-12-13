package com.colegioconnect.listings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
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

@SpringBootTest(properties="app.listings.close-cron=-")
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ListingLifecycleFixtures.FixedTime.class})
class TeamPublishingIntegrationTest extends ListingLifecycleFixtures {
    @Autowired TeamPublishing teams;

    private TeamPublishing.ProjectDraft draft(String title, long version) {
        return new TeamPublishing.ProjectDraft(title, "Map island streams", "Equipment and mentoring", FUTURE, version);
    }

    @Test void membershipRequiresInvitationAndConsentAndDoesNotGrantPublishing() {
        var owner = student();
        var member = activeVerifiedUser("peer@upr.edu", Role.STUDENT);
        var other = activeVerifiedUser("other@upr.edu", Role.STUDENT).getId();
        var team = teams.create(owner.id(), "River lab");
        teams.invite(owner.id(), team, member.getEmail());
        teams.invite(owner.id(), team, member.getEmail());
        assertThat(teams.mine(owner.id()).stream().filter(row -> row.id().equals(team)).findFirst().orElseThrow().members()).isEmpty();
        var invitation = teams.mine(member.getId()).getFirst();
        assertThat(invitation.access()).isEqualTo(TeamPublishing.Access.INVITED);
        assertThat(invitation.projects()).isEmpty();
        expectStatus(FORBIDDEN, () -> teams.accept(other, team, "Other"));
        teams.accept(member.getId(), team, "Peer");
        assertThat(teams.mine(member.getId()).getFirst().access()).isEqualTo(TeamPublishing.Access.MEMBER);
        expectStatus(FORBIDDEN, () -> teams.invite(member.getId(), team, "other@upr.edu"));
        expectStatus(FORBIDDEN, () -> teams.save(member.getId(), team, null, draft("Water", 0)));
        var roster = teams.mine(owner.id()).stream().filter(row -> row.id().equals(team)).findFirst().orElseThrow().members();
        assertThat(roster).hasSize(1);
        expectStatus(FORBIDDEN, () -> teams.remove(other, team, roster.getFirst().id()));
        teams.remove(owner.id(), team, roster.getFirst().id());
        assertThat(teams.mine(member.getId())).isEmpty();
    }

    @Test void withdrawnOrDeclinedInvitationsCannotBeUsed() {
        var owner = student();
        var student = activeVerifiedUser("invite@upr.edu", Role.STUDENT);
        teams.invite(owner.id(), owner.team(), student.getEmail());
        teams.withdraw(owner.id(), owner.team(), student.getEmail());
        expectStatus(FORBIDDEN, () -> teams.accept(student.getId(), owner.team(), "Peer"));
        teams.invite(owner.id(), owner.team(), student.getEmail());
        teams.leave(student.getId(), owner.team());
        expectStatus(FORBIDDEN, () -> teams.accept(student.getId(), owner.team(), "Peer"));
        teams.invite(owner.id(), owner.team(), student.getEmail());
        teams.accept(student.getId(), owner.team(), "Peer");
        teams.withdraw(owner.id(), owner.team(), student.getEmail());
        assertThat(teams.mine(student.getId()).getFirst().access()).isEqualTo(TeamPublishing.Access.MEMBER);
        teams.leave(student.getId(), owner.team());
        assertThat(teams.mine(student.getId())).isEmpty();
    }

    @Test void requiredSupportAndOwnershipAreCheckedAtHttpBoundary() throws Exception {
        var owner = student();
        String path = "/api/student/teams/" + owner.team() + "/projects";
        for (String support : new String[]{"", "  ", "someone (at) upr.edu", "555 555 1234"}) {
            String body = """
                    {"title":"Project","description":"Prototype","support":"%s","deadline":"2030-01-01T00:00:00Z","version":0}
                    """.formatted(support);
            mockMvc.perform(post(path).with(authentication(authenticationFor(owner.user()))).with(csrf())
                    .contentType("application/json").content(body)).andExpect(status().isBadRequest());
        }
        var stranger = activeVerifiedUser("stranger@upr.edu", Role.STUDENT);
        mockMvc.perform(get("/api/student/teams").with(authentication(authenticationFor(stranger))))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        assertThat(teams.mine(owner.id()).getFirst().projects()).isEmpty();
    }

    @Test void onlyReviewedCurrentOwnerProjectsAreVisible() throws Exception {
        var owner = student();
        var mod = activeVerifiedUser("review@upr.edu", Role.MODERATOR);
        var other = activeVerifiedUser("other@upr.edu", Role.STUDENT);
        var team = teams.create(other.getId(), "Other team");
        var id = teams.save(owner.id(), owner.team(), null, draft("Draft", 0));
        expectStatus(FORBIDDEN, () -> teams.save(other.getId(), team, id, draft("Foreign", 0)));
        expectStatus(FORBIDDEN, () -> teams.transition(other.getId(), owner.team(), id, TeamPublishing.Command.SUBMIT, 0));
        teams.save(owner.id(), owner.team(), id, draft("Watershed", 0));
        expectStatus(CONFLICT, () -> teams.save(owner.id(), owner.team(), id, draft("Stale", 0)));
        expectStatus(CONFLICT, () -> teams.transition(owner.id(), owner.team(), id, TeamPublishing.Command.SUBMIT, 0));
        teams.transition(owner.id(), owner.team(), id, TeamPublishing.Command.SUBMIT, 1);
        assertThat(state(id)).isEqualTo("IN_REVIEW");
        assertThat(visible()).isEmpty();
        expectStatus(CONFLICT, () -> teams.save(owner.id(), owner.team(), id, draft("Late", 1)));
        assign(owner.user(), Role.MODERATOR, null);
        expectStatus(FORBIDDEN, () -> lifecycle.moderate(owner.id(), id, ListingModeration.APPROVE));
        lifecycle.moderate(mod.getId(), id, ListingModeration.REJECT);
        teams.transition(owner.id(), owner.team(), id, TeamPublishing.Command.REOPEN, 1);
        teams.save(owner.id(), owner.team(), id, draft("Rain", 1));
        teams.transition(owner.id(), owner.team(), id, TeamPublishing.Command.SUBMIT, 2);
        lifecycle.moderate(mod.getId(), id, ListingModeration.APPROVE);
        assertThat(visible()).containsExactly(id);
        mockMvc.perform(get("/api/listings/{id}/details", id).with(authentication(authenticationFor(other))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sourceLabel").value("Verified student project"))
                .andExpect(jsonPath("$.categoryDetail").value("Equipment and mentoring"))
                .andExpect(jsonPath("$.publisherId").doesNotExist()).andExpect(jsonPath("$.members").doesNotExist())
                .andExpect(jsonPath("$.email").doesNotExist());
        jdbc.update("DELETE FROM role_assignments WHERE user_id=?", owner.id());
        assertThat(visible()).isEmpty();
        expectStatus(FORBIDDEN, () -> teams.mine(owner.id()));
    }

    @Test void noAnonymousNonStudentOrContactBearingWrites() throws Exception {
        var owner = student();
        mockMvc.perform(get("/api/student/teams")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/student/teams").with(authentication(authenticationFor(office().user()))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/student/teams").with(authentication(authenticationFor(owner.user())))
                .contentType("application/json").content("{\"name\":\"Team\"}")).andExpect(status().isForbidden());
        for (String text : new String[]{"test@example.org","787-555-0100","https://example.org","@profile"}) {
            expectStatus(BAD_REQUEST, () -> teams.create(owner.id(), text));
            expectStatus(BAD_REQUEST, () -> teams.save(owner.id(), owner.team(), null, draft(text,0)));
        }
    }
}
