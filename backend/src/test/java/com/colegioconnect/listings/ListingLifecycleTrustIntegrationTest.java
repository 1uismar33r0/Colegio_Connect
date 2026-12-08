package com.colegioconnect.listings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import com.colegioconnect.TestcontainersConfiguration;
import com.colegioconnect.organizations.entity.ApprovalStatus;

@SpringBootTest(properties = "app.listings.close-cron=-")
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ListingLifecycleFixtures.FixedTime.class})
class ListingLifecycleTrustIntegrationTest extends ListingLifecycleFixtures {
    // Test-scope substitute for #17. Production has no trusted-publisher decision yet.
    @MockitoBean ListingPublicationPolicy policy;

    @Test
    void positiveDecisionPublishesEligibleOfficeAndCompanyOnly() {
        for (Publisher owner : List.of(office(), company(ApprovalStatus.APPROVED))) {
            UUID trusted = listing(owner, "DRAFT", "JOB", FUTURE);
            UUID needsReview = listing(owner, "DRAFT", "JOB", FUTURE);
            when(policy.canPublishDirectly(owner.id(), trusted)).thenReturn(true);

            assertThat(lifecycle.submit(owner.id(), trusted)).isEqualTo(ListingStatus.PUBLISHED);
            assertThat(state(trusted)).isEqualTo("PUBLISHED");
            assertThat(dates(trusted)).isEqualTo(new Dates(NOW, FUTURE));
            assertThat(lifecycle.submit(owner.id(), needsReview)).isEqualTo(ListingStatus.IN_REVIEW);
            assertThat(visible()).contains(trusted).doesNotContain(needsReview);
        }
    }

    @Test
    void positiveDecisionStillRequiresStudentProjectReview() {
        Publisher owner = student();
        UUID id = listing(owner, "DRAFT", "CAPSTONE", FUTURE);
        when(policy.canPublishDirectly(owner.id(), id)).thenReturn(true);
        assertThat(lifecycle.submit(owner.id(), id)).isEqualTo(ListingStatus.IN_REVIEW);
        assertThat(state(id)).isEqualTo("IN_REVIEW");
        assertThat(visible()).isEmpty();
    }

    @Test
    void positiveDecisionCannotPublishAnExpiredListing() {
        Publisher owner = office();
        UUID id = listing(owner, "DRAFT", "JOB", NOW);
        when(policy.canPublishDirectly(owner.id(), id)).thenReturn(true);
        assertThatThrownBy(() -> lifecycle.submit(owner.id(), id))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().is4xxClientError()).isTrue());
        assertThat(state(id)).isEqualTo("DRAFT");
        assertThat(visible()).isEmpty();
    }
}
