package com.colegioconnect.listings;

import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.http.MediaType;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.*;
import com.colegioconnect.TestcontainersConfiguration;
import com.colegioconnect.organizations.entity.ApprovalStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

@SpringBootTest(properties="app.listings.close-cron=-")
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ListingLifecycleFixtures.FixedTime.class})
class CompanyPublishingIntegrationTest extends ListingLifecycleFixtures {
    @Autowired CompanyPublishing publishing;

    @Test void categoryRoundTripsAndConcurrentEditorsCannotOverwriteNewerContent() {
        var owner = company(ApprovalStatus.APPROVED);
        for (var type : CompanyPublishing.Category.values()) {
            var draft = new CompanyPublishing.Draft("A title","Description",type,"Specific requirements",FUTURE,0);
            var id = publishing.create(owner.id(),null,draft);
            publishing.edit(owner.id(),id,draft);
            expectStatus(CONFLICT, () -> publishing.edit(owner.id(),id,draft));
            assertThat(publishing.mine(owner.id(),null)).anyMatch(e -> e.id().equals(id) && e.category().name().equals(type.name()));
            assertThat(publishing.transition(owner.id(),id,CompanyPublishing.Action.SUBMIT,null)).isEqualTo(ListingStatus.IN_REVIEW);
            expectStatus(NOT_FOUND, () -> feed.details(id));
        }
    }

    @Test void companyEndpointRejectsResearchMissingFieldsAndPastDeadlines() throws Exception {
        var session = login(company(ApprovalStatus.APPROVED).user(),
                MockMvcResultMatchers.status().isOk());
        String valid = """
                {"title":"Sample","summary":"Duties","category":"INTERNSHIP",
                 "categoryDetail":"Learn calibration","deadline":"2026-12-10T15:00:00Z"}
                """;
        for (String invalid : new String[] {valid.replace("INTERNSHIP","RESEARCH_POSITION"),
                valid.replace("INTERNSHIP","RESEARCH_PARTICIPATION"), valid.replace("Learn calibration"," "),
                valid.replace("2026-12-10","2020-01-01")}) {
            mockMvc.perform(MockMvcRequestBuilders.post("/api/company/listings")
                    .session(session).with(SecurityMockMvcRequestPostProcessors.csrf())
                    .contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(MockMvcResultMatchers.status().isBadRequest());
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM listings",Integer.class)).isZero();
    }

    @Test void losingApprovalBlocksAllWritesIncludingExistingDraft() {
        var owner = company(ApprovalStatus.APPROVED);
        var draft = new CompanyPublishing.Draft("Title","Summary",CompanyPublishing.Category.JOB,"Responsibilities",FUTURE,0);
        var id = publishing.create(owner.id(),null,draft);
        for (var status : new ApprovalStatus[]{ApprovalStatus.PENDING, ApprovalStatus.REJECTED}) {
            jdbc.update("UPDATE organizations SET approval_status=? WHERE id=?",status.name(),owner.org().getId());
            expectStatus(FORBIDDEN, () -> publishing.create(owner.id(),null,draft));
            expectStatus(FORBIDDEN, () -> publishing.edit(owner.id(),id,draft));
            expectStatus(FORBIDDEN, () -> publishing.transition(owner.id(),id,CompanyPublishing.Action.SUBMIT,null));
        }
    }
}
