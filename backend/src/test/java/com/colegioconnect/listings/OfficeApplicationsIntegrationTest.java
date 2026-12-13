package com.colegioconnect.listings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

import com.colegioconnect.TestcontainersConfiguration;
import com.colegioconnect.listings.ApplicationService.*;
import com.colegioconnect.notifications.FakeEmailSender;
import com.colegioconnect.organizations.entity.ApprovalStatus;
import com.colegioconnect.organizations.entity.Role;

/** #31/#33: applications beyond company internships. Offices receive responses; company capstone calls too (I10). */
@SpringBootTest(properties = {"app.listings.close-cron=-", "app.mail.provider=fake"})
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ListingLifecycleFixtures.FixedTime.class})
class OfficeApplicationsIntegrationTest extends ListingLifecycleFixtures {
    @Autowired ApplicationService apps;
    @Autowired FakeEmailSender mail;
    static final Fields SHARED = new Fields(Area.ENGINEERING, null);
    static final String EMAIL = "office.applicant@upr.edu";
    UUID student;

    @BeforeEach
    void setup() {
        student = activeVerifiedUser(EMAIL, Role.STUDENT).getId();
        apps.saveProfile(student, new Fields(Area.ENGINEERING, Level.UNDERGRADUATE));
        mail.clear();
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM listing_responses");
    }

    @Test
    void officeListingTakesApplicationsAndOnlyItsPosterSeesThem() {
        var office = office();
        var listing = listing(office, "PUBLISHED", "RESEARCH_POSITION", FUTURE);
        UUID id = apps.apply(student, listing, SHARED);

        // The original poster sees the application with only the field the student chose.
        var receipts = apps.applicants(office.id(), listing, TrustLabel.VERIFIED_UPRM_INSTITUTION);
        assertThat(receipts).extracting(Receipt::id).containsExactly(id);
        assertThat(receipts.getFirst().studyArea()).isEqualTo("ENGINEERING");
        assertThat(receipts.getFirst().studyLevel()).isNull();

        // A colleague in the same office can't read it.
        var colleague = activeVerifiedUser("office.colleague@upr.edu");
        assign(colleague, Role.INSTITUTIONAL, office.org());
        expectStatus(NOT_FOUND, () -> apps.applicants(colleague.getId(), listing, TrustLabel.VERIFIED_UPRM_INSTITUTION));
        expectStatus(NOT_FOUND, () -> apps.applicant(colleague.getId(), listing, id, TrustLabel.VERIFIED_UPRM_INSTITUTION));

        // Another organization can't read it or ask for contact (cross-org, #33 AC1).
        var company = company(ApprovalStatus.APPROVED);
        expectStatus(NOT_FOUND, () -> apps.applicants(company.id(), listing, TrustLabel.VERIFIED_UPRM_INSTITUTION));
        expectStatus(NOT_FOUND, () -> apps.request(company.id(), listing, id, company.user().getEmail(), TrustLabel.VERIFIED_UPRM_INSTITUTION));
    }

    @Test
    void contactIsReleasedOnlyAfterAcceptanceAndHiddenWhenTheOfficeRoleEnds() {
        var office = office();
        var listing = listing(office, "PUBLISHED", "RESEARCH_PARTICIPATION", FUTURE);
        UUID id = apps.apply(student, listing, SHARED);

        apps.request(office.id(), listing, id, office.user().getEmail(), TrustLabel.VERIFIED_UPRM_INSTITUTION);
        assertThat(apps.applicant(office.id(), listing, id, TrustLabel.VERIFIED_UPRM_INSTITUTION).studentEmail()).isNull();
        assertThat(apps.mine(student).getFirst().companyEmail()).isNull();

        apps.decide(student, id, Decision.ACCEPT, EMAIL);
        assertThat(apps.applicant(office.id(), listing, id, TrustLabel.VERIFIED_UPRM_INSTITUTION).studentEmail()).isEqualTo(EMAIL);
        assertThat(apps.mine(student).getFirst().companyEmail()).isEqualTo(office.user().getEmail());

        // If the office role is removed, the poster loses access and the student no longer sees the address.
        jdbc.update("DELETE FROM role_assignments WHERE role = 'INSTITUTIONAL' AND user_id = ?", office.id());
        expectStatus(FORBIDDEN, () -> apps.applicant(office.id(), listing, id, TrustLabel.VERIFIED_UPRM_INSTITUTION));
        assertThat(apps.mine(student).getFirst().companyEmail()).isNull();
    }

    @Test
    void studentsCanRespondToCompanyCapstoneCallsButNotToStudentProjects() {
        var company = company(ApprovalStatus.APPROVED);
        var call = listing(company, "PUBLISHED", "CAPSTONE", FUTURE);
        UUID id = apps.apply(student, call, SHARED);
        assertThat(apps.applicants(company.id(), call, TrustLabel.APPROVED_EXTERNAL_COMPANY)).extracting(Receipt::id).containsExactly(id);

        // Student team projects use Express Interest (#50), not applications.
        var project = listing(student(), "PUBLISHED", "CAPSTONE", FUTURE);
        expectStatus(NOT_FOUND, () -> apps.apply(student, project, SHARED));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
    void ownerCannotUseTheOtherPublisherFamily(boolean institutional) throws Exception {
        var owner = institutional ? office() : company(ApprovalStatus.APPROVED);
        var listing = listing(owner, "PUBLISHED", "JOB", FUTURE);
        var id = apps.apply(student, listing, SHARED);
        var session = login(owner.user(), status().isOk());
        String family = institutional ? "company" : "institution";
        String route = "/api/" + family + "/listings/" + listing + "/applicants";
        mockMvc.perform(get(route).session(session)).andExpect(status().isNotFound());
        mockMvc.perform(get(route + "/" + id).session(session)).andExpect(status().isNotFound());
        mockMvc.perform(post(route + "/" + id + "/request-contact").session(session).with(csrf())
                .contentType("application/json").content("{\"email\":\"synthetic@example.test\"}"))
                .andExpect(status().isNotFound());
        assertThat(apps.mine(student).getFirst().introduction()).isEqualTo("NONE");
    }

    @Test
    void officeEndpointServesTheOriginalPosterOnly() throws Exception {
        var office = office();
        var listing = listing(office, "PUBLISHED", "JOB", FUTURE);
        apps.apply(student, listing, SHARED);
        String route = "/api/institution/listings/" + listing + "/applicants";

        mockMvc.perform(get(route).session(login(office.user(), status().isOk())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        var colleague = activeVerifiedUser("endpoint.colleague@upr.edu");
        assign(colleague, Role.INSTITUTIONAL, office.org());
        mockMvc.perform(get(route).session(login(colleague, status().isOk())))
                .andExpect(status().isNotFound());
    }
}
