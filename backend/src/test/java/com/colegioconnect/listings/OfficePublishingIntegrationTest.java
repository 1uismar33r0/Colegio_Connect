package com.colegioconnect.listings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpStatus.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.SQLException;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionTemplate;

import com.colegioconnect.TestcontainersConfiguration;
import com.colegioconnect.organizations.entity.ApprovalStatus;
import com.colegioconnect.organizations.entity.Role;

@SpringBootTest(properties = "app.listings.close-cron=-")
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ListingLifecycleFixtures.FixedTime.class})
class OfficePublishingIntegrationTest extends ListingLifecycleFixtures {
    @Autowired OfficePublishing publishing;
    @Autowired TransactionTemplate transactions;

    @Test
    void draftWriteKeepsMembershipUntilCommit() {
        var office = office();
        transactions.executeWithoutResult(tx -> {
            publishing.create(office.id(), null, draft(OpportunityType.JOB, 0));
            // An independent transaction cannot revoke this grant while the draft write is pending.
            try (var other = jdbc.getDataSource().getConnection();
                 var role = other.prepareStatement("SELECT id FROM role_assignments WHERE user_id=? FOR UPDATE NOWAIT")) {
                role.setObject(1, office.id());
                assertThatThrownBy(role::executeQuery)
                        .isInstanceOfSatisfying(SQLException.class,
                                error -> assertThat(error.getSQLState()).isEqualTo("55P03"));
            } catch (SQLException error) {
                throw new AssertionError(error);
            }
        });
    }

    private OfficePublishing.OfficeDraft draft(OpportunityType type, long version) {
        return draft(type, version, null);
    }

    private OfficePublishing.OfficeDraft draft(OpportunityType type, long version, String formUrl) {
        return new OfficePublishing.OfficeDraft("A title", "Description", type, "Specific requirements", FUTURE, version, formUrl);
    }

    @Test
    void officePublishesAllSixCategoriesDirectly() {
        var office = office();
        for (var type : OpportunityType.values()) {
            var id = publishing.create(office.id(), null, draft(type, 0));
            publishing.edit(office.id(), id, draft(type, 0));
            // A second edit with the old version must not overwrite the newer content.
            expectStatus(CONFLICT, () -> publishing.edit(office.id(), id, draft(type, 0)));
            assertThat(publishing.mine(office.id(), null))
                    .anyMatch(e -> e.id().equals(id) && e.category() == type);
            // An unflagged office publishes directly (no review), and the listing is discoverable.
            assertThat(publishing.transition(office.id(), id, OfficePublishing.Action.SUBMIT, null))
                    .isEqualTo(ListingStatus.PUBLISHED);
            assertThat(visible()).contains(id);
        }
        assertThat(jdbc.queryForList("SELECT DISTINCT trust_label FROM listings", String.class))
                .containsExactly("VERIFIED_UPRM_INSTITUTION");
    }

    @Test
    void researchParticipationCanLinkAnExternalHttpsForm() {
        var office = office();
        String form = "https://forms.gle/synthetic-study";
        var id = publishing.create(office.id(), null, draft(OpportunityType.RESEARCH_PARTICIPATION, 0, form.replace("https:", "HTTPS:")));
        assertThat(publishing.mine(office.id(), null))
                .anyMatch(e -> e.id().equals(id) && form.equals(e.externalFormUrl()));

        // The link is optional, and only research participation can have one.
        publishing.edit(office.id(), id, draft(OpportunityType.RESEARCH_PARTICIPATION, 0, " "));
        assertThat(publishing.mine(office.id(), null))
                .anyMatch(e -> e.id().equals(id) && e.externalFormUrl() == null);
        expectStatus(BAD_REQUEST, () -> publishing.create(office.id(), null,
                draft(OpportunityType.RESEARCH_POSITION, 0, form)));
        for (String bad : new String[] {"http://forms.gle/x", "javascript:alert(1)", "forms.gle/x"}) {
            expectStatus(BAD_REQUEST, () -> publishing.create(office.id(), null,
                    draft(OpportunityType.RESEARCH_PARTICIPATION, 0, bad)));
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM listings", Integer.class)).isOne();
    }

    @Test
    void studentDetailsFollowSavedLinkAndListingVisibility() throws Exception {
        var office = office();
        var session = login(student().user(), status().isOk());
        String form = "https://example.org/research/form";
        for (String link : new String[] {form, null}) {
            var id = publishing.create(office.id(), null, draft(OpportunityType.RESEARCH_PARTICIPATION, 0, link));
            var detail = get("/api/listings/{id}/details", id).session(session);
            mockMvc.perform(detail).andExpect(status().isNotFound());
            publishing.transition(office.id(), id, OfficePublishing.Action.SUBMIT, null);
            var result = mockMvc.perform(detail).andExpect(status().isOk());
            if (link == null) result.andExpect(jsonPath("$.externalFormUrl").isEmpty());
            else result.andExpect(jsonPath("$.externalFormUrl").value(link));
            jdbc.update("UPDATE listings SET status='HIDDEN' WHERE id=?", id);
            mockMvc.perform(detail).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.externalFormUrl").doesNotExist());
        }
    }

    @Test
    void onlyTheOriginalPosterWithACurrentOfficeRoleCanWrite() {
        var office = office();
        var id = publishing.create(office.id(), null, draft(OpportunityType.RESEARCH_POSITION, 0));

        // A colleague in the same office can't edit or submit someone else's draft.
        var colleague = activeVerifiedUser("colleague@upr.edu");
        assign(colleague, Role.INSTITUTIONAL, office.org());
        expectStatus(NOT_FOUND, () -> publishing.edit(colleague.getId(), id, draft(OpportunityType.RESEARCH_POSITION, 0)));
        expectStatus(NOT_FOUND, () -> publishing.transition(colleague.getId(), id, OfficePublishing.Action.SUBMIT, null));

        // A company member can't use the office endpoints.
        var company = company(ApprovalStatus.APPROVED);
        expectStatus(FORBIDDEN, () -> publishing.create(company.id(), null, draft(OpportunityType.JOB, 0)));

        // Losing the INSTITUTIONAL role blocks every write, including the existing draft.
        jdbc.update("DELETE FROM role_assignments WHERE user_id = ? AND role = 'INSTITUTIONAL'", office.id());
        expectStatus(FORBIDDEN, () -> publishing.create(office.id(), null, draft(OpportunityType.JOB, 0)));
        expectStatus(FORBIDDEN, () -> publishing.edit(office.id(), id, draft(OpportunityType.RESEARCH_POSITION, 0)));
        expectStatus(FORBIDDEN, () -> publishing.transition(office.id(), id, OfficePublishing.Action.SUBMIT, null));
        assertThat(state(id)).isEqualTo("DRAFT");
    }

    @Test
    void endpointRejectsMissingFieldsPastDeadlinesAndNonOfficeAccounts() throws Exception {
        String valid = """
                {"title":"Lab assistant","summary":"Help in the lab","category":"RESEARCH_POSITION",
                 "categoryDetail":"Basic Python","deadline":"2026-12-10T15:00:00Z","version":0}
                """;
        var officeSession = login(office().user(), status().isOk());
        for (String invalid : new String[] {valid.replace("Basic Python", " "),
                valid.replace("2026-12-10", "2020-01-01"), valid.replace("RESEARCH_POSITION", "EVENT")}) {
            mockMvc.perform(post("/api/institution/listings").session(officeSession).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest());
        }
        var companySession = login(company(ApprovalStatus.APPROVED).user(), status().isOk());
        mockMvc.perform(post("/api/institution/listings").session(companySession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(valid))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM listings", Integer.class)).isZero();

        mockMvc.perform(post("/api/institution/listings").session(officeSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(valid))
                .andExpect(status().isCreated());
    }
}
