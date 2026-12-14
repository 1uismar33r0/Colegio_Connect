package com.colegioconnect.listings;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.colegioconnect.TestcontainersConfiguration;
import com.colegioconnect.organizations.entity.ApprovalStatus;
import com.colegioconnect.organizations.entity.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

@SpringBootTest(properties="app.listings.close-cron=-")
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ListingLifecycleFixtures.FixedTime.class})
class PublisherProfilesTest extends ListingLifecycleFixtures {
    private static final String PATH = "/api/me/publisher-profiles";

    @AfterEach void clearOwners() {
        jdbc.update("DELETE FROM company_registration_details");
        jdbc.update("DELETE FROM company_application_owners");
    }

    @Test void scopedToActiveMembershipEvenOnExistingSessions() throws Exception {
        var publisher = office();
        var other = company(ApprovalStatus.APPROVED);
        var session = login(publisher.user(), status().isOk());
        mockMvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(PATH).session(session).param("organizationId",other.org().getId().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(publisher.org().getId().toString()))
                .andExpect(jsonPath("$[0].name").value(publisher.org().getName()))
                .andExpect(jsonPath("$[0].email").doesNotExist());
        assign(publisher.user(), Role.INSTITUTIONAL, organization(ApprovalStatus.APPROVED));
        mockMvc.perform(get(PATH).session(session)).andExpect(jsonPath("$.length()").value(2));
        jdbc.update("DELETE FROM role_assignments WHERE user_id=?",publisher.id());
        mockMvc.perform(get(PATH).session(session)).andExpect(status().isForbidden());
        mockMvc.perform(get(PATH).with(authentication(authenticationFor(student().user())))).andExpect(status().isForbidden());
    }

    @Test void applicationOwnerSeesPendingStatusButLosesAccessWithoutApprovedMembership() throws Exception {
        var applicant = company(ApprovalStatus.PENDING);
        var auth = authentication(authenticationFor(applicant.user()));
        jdbc.update("DELETE FROM role_assignments WHERE user_id=?",applicant.id());
        jdbc.update("INSERT INTO company_application_owners(organization_id,user_id) VALUES (?,?)",
                applicant.org().getId(),applicant.id());
        jdbc.update("INSERT INTO company_registration_details(organization_id,user_id,name,description) VALUES (?,?,?,?)",
                applicant.org().getId(),applicant.id(),"Synthetic company","Field work");
        mockMvc.perform(get(PATH).with(auth)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].approval").value("PENDING"))
                .andExpect(jsonPath("$[0].description").value("Field work"));
        jdbc.update("UPDATE organizations SET approval_status='APPROVED' WHERE id=?",applicant.org().getId());
        mockMvc.perform(get(PATH).with(auth)).andExpect(status().isForbidden());
        assign(applicant.user(),Role.COMPANY,applicant.org());
        mockMvc.perform(get(PATH).with(auth)).andExpect(jsonPath("$[0].approval").value("APPROVED"));
        jdbc.update("UPDATE users SET status='SUSPENDED' WHERE id=?",applicant.id());
        mockMvc.perform(get(PATH).with(auth)).andExpect(status().isForbidden());
    }
}
