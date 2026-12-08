package com.colegioconnect.listings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

import com.colegioconnect.TestcontainersConfiguration;

@SpringBootTest(properties = "app.listings.close-cron=* * * * * *")
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ListingLifecycleFixtures.FixedTime.class})
class ListingLifecycleSchedulerIntegrationTest extends ListingLifecycleFixtures {
    @Test
    void scheduledJobClosesExpiredPublishedRowsWithoutAnyServiceCall() {
        Publisher owner = office();
        UUID future = listing(owner, "PUBLISHED", "JOB", FUTURE);
        UUID overdue = listing(owner, "PUBLISHED", "JOB", PAST);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(state(overdue)).isEqualTo("CLOSED"));
        assertThat(state(future)).isEqualTo("PUBLISHED");
        assertThat(visible()).containsExactly(future);
    }
}
