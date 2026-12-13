package com.colegioconnect.listings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;
import com.colegioconnect.TestcontainersConfiguration;
import com.colegioconnect.notifications.EmailMessage;

@SpringBootTest(properties={"app.listings.close-cron=-","app.mail.provider=fake"})
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ListingLifecycleFixtures.FixedTime.class})
class SponsorshipPrivacyTest extends SponsorshipFixtures {
    @Autowired TransactionTemplate tx;

    @Test void pendingReceiptsAreScalarAndContainNoPrivateValuesEvenAfterReload() throws Exception {
        for (var user : List.of(owner.user(),peer,sponsor.user())) {
            var session = login(user,status().isOk());
            String path = user == sponsor.user()
                    ? "/api/company/interests?organizationId=" + sponsor.org().getId()
                    : "/api/student/interests";
            for (int n=0; n<2; n++) {
                String body = mockMvc.perform(get(path).session(session)).andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString();
                var rows = new ObjectMapper().readTree(body);
                assertThat(rows.size()).isOne();
                var row = rows.get(0);
                assertThat(row.propertyNames()).containsExactlyInAnyOrder("id","project","company","submittedAt","status","support");
                for (String key : row.propertyNames()) assertThat(row.get(key).isString()).as(key).isTrue();
                assertThat(body).doesNotContain("@","MemberAlias",owner.id().toString(),peer.getId().toString(),
                        sponsor.id().toString(),owner.team().toString());
                assertThat(row.get("status").asString()).isEqualTo("PENDING");
            }
        }
    }

    @Test void rollbackDoesNotNotifyOrAuditAndInvitationsDoNotCount() {
        assertThat(mail.getSentMessages()).extracting(EmailMessage::to)
                .containsExactlyInAnyOrder(owner.user().getEmail(),peer.getEmail());
        assertThat(mail.getSentMessages()).allSatisfy(m -> assertThat(m.body())
                .doesNotContain("@","MemberAlias","Equipment loans",request.toString()));
        mail.clear();
        var next = listing(owner,"PUBLISHED","CAPSTONE",FUTURE);
        var rolledBack = tx.execute(transaction -> {
            var id = interests.send(sponsor.id(),sponsor.org().getId(),next,"Mentoring");
            transaction.setRollbackOnly();
            return id;
        });
        assertThat(rolledBack).isNotNull();
        assertThat(mail.getSentMessages()).isEmpty();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE target_id=?",Integer.class,rolledBack)).isZero();
        assertThat(interests.incoming(peer.getId(),0)).hasSize(1);
    }
}
