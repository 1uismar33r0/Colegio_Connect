package com.colegioconnect.listings;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.http.HttpStatus.*;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import com.colegioconnect.TestcontainersConfiguration;
import com.colegioconnect.listings.ApplicationService.*;
import com.colegioconnect.notifications.FakeEmailSender;
import com.colegioconnect.organizations.entity.*;

@SpringBootTest(properties={"app.listings.close-cron=-","app.mail.provider=fake"})
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ListingLifecycleFixtures.FixedTime.class})
class ApplicationPrivacyIntegrationTest extends ListingLifecycleFixtures {
    @Autowired ApplicationService apps;
    @Autowired CompanyDashboardService dashboard;
    @Autowired FakeEmailSender mail;
    Publisher owner;
    UUID student, listing;
    static final Fields SHARED=new Fields(Area.SCIENCE,null);
    static final String EMAIL="applicant@upr.edu";
    @BeforeEach void setup() {
        owner=company(ApprovalStatus.APPROVED);
        student=activeVerifiedUser(EMAIL,Role.STUDENT).getId();
        listing=listing(owner,"PUBLISHED","INTERNSHIP",FUTURE);
        apps.saveProfile(student,new Fields(Area.SCIENCE,Level.GRADUATE));
        mail.clear();
    }
    @AfterEach void cleanup(){jdbc.update("DELETE FROM listing_responses");}

    @Test void simultaneousApplicationsPersistExactlyOneSnapshotAndReceipt() throws Exception {
        try(var threads=Executors.newFixedThreadPool(2)) {
            var gate=new CyclicBarrier(2);
            Callable<UUID> submit=()->{gate.await(5,TimeUnit.SECONDS);return apps.apply(student,listing,SHARED);};
            var a=threads.submit(submit);var b=threads.submit(submit);
            assertThat(a.get(10,TimeUnit.SECONDS)).isEqualTo(b.get(10,TimeUnit.SECONDS));
        }
        apps.saveProfile(student,new Fields(Area.OTHER,null));
        var receipt=apps.mine(student).getFirst();
        assertThat(receipt.studyArea()).isEqualTo("SCIENCE");
        assertThat(receipt.studyLevel()).isNull();
        assertThat(jdbc.queryForObject("SELECT shared_fields::text FROM listing_responses WHERE id=?",String.class,receipt.id()))
                .isEqualTo("{\"studyArea\": \"SCIENCE\"}");
        assertThat(mail.getSentMessages()).hasSize(1);
    }

    @Test void deadlineRoleAndPreviewAreCheckedBeforeFirstApplication(){
        expectStatus(CONFLICT,()->apps.apply(student,listing,new Fields(Area.OTHER,null)));
        expectStatus(FORBIDDEN,()->apps.apply(owner.id(),listing,SHARED));
        jdbc.update("UPDATE listings SET closes_at=? WHERE id=?",java.sql.Timestamp.from(NOW),listing);
        expectStatus(NOT_FOUND,()->apps.apply(student,listing,SHARED));
        assertThat(apps.mine(student)).isEmpty();
    }

    @Test void sameOrganizationColleagueCannotReadCountOrRequestAndRevocationRemovesContact(){
        var colleague=companyMember("colleague@example.test",owner.org());
        UUID id=apps.apply(student,listing,SHARED);
        expectStatus(NOT_FOUND,()->apps.applicants(colleague.id(),listing, TrustLabel.APPROVED_EXTERNAL_COMPANY));
        expectStatus(NOT_FOUND,()->apps.applicant(colleague.id(),listing,id, TrustLabel.APPROVED_EXTERNAL_COMPANY));
        expectStatus(NOT_FOUND,()->apps.request(colleague.id(),listing,id,colleague.user().getEmail(), TrustLabel.APPROVED_EXTERNAL_COMPANY));
        assertThat(dashboard.forOrganization(colleague.id(),null).stats().responses()).isZero();
        apps.request(owner.id(),listing,id,owner.user().getEmail(), TrustLabel.APPROVED_EXTERNAL_COMPANY);
        assertThat(apps.applicant(owner.id(),listing,id, TrustLabel.APPROVED_EXTERNAL_COMPANY).studentEmail()).isNull();
        assertThat(apps.mine(student).getFirst().companyEmail()).isNull();
        var stranger=activeVerifiedUser("other@upr.edu",Role.STUDENT);
        expectStatus(NOT_FOUND,()->apps.decide(stranger.getId(),id,Decision.ACCEPT,stranger.getEmail()));
        expectStatus(CONFLICT,()->apps.decide(student,id,Decision.ACCEPT,"different@example.test"));
        apps.decide(student,id,Decision.ACCEPT,EMAIL);
        assertThat(apps.mine(student).getFirst().companyEmail()).isEqualTo(owner.user().getEmail());
        assertThat(apps.applicant(owner.id(),listing,id, TrustLabel.APPROVED_EXTERNAL_COMPANY).studentEmail()).isEqualTo(EMAIL);
        jdbc.update("DELETE FROM role_assignments WHERE role='COMPANY' AND user_id=?",owner.id());
        expectStatus(FORBIDDEN,()->apps.applicant(owner.id(),listing,id, TrustLabel.APPROVED_EXTERNAL_COMPANY));
        assertThat(apps.mine(student).getFirst().companyEmail()).isNull();
        assertThat(mail.getSentMessages()).allSatisfy(m->assertThat(m.body()).doesNotContain("@","SCIENCE","GRADUATE"));
    }

    @Test void declineIsFinalAndWithdrawalRemovesCompanyAccess() {
        UUID id=apps.apply(student,listing,SHARED);
        apps.request(owner.id(),listing,id,owner.user().getEmail(), TrustLabel.APPROVED_EXTERNAL_COMPANY);
        apps.decide(student,id,Decision.DECLINE,null);
        expectStatus(CONFLICT,()->apps.decide(student,id,Decision.ACCEPT,EMAIL));
        var response=apps.applicant(owner.id(),listing,id, TrustLabel.APPROVED_EXTERNAL_COMPANY);
        assertThat(response.companyEmail()).isNull();
        assertThat(response.studentEmail()).isNull();
        apps.withdraw(student,id);
        assertThat(apps.applicants(owner.id(),listing, TrustLabel.APPROVED_EXTERNAL_COMPANY)).isEmpty();
        expectStatus(NOT_FOUND,()->apps.applicant(owner.id(),listing,id, TrustLabel.APPROVED_EXTERNAL_COMPANY));
        assertThat(apps.mine(student).getFirst().status()).isEqualTo("WITHDRAWN");
    }
}
