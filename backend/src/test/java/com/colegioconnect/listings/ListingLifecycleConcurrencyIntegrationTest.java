package com.colegioconnect.listings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.colegioconnect.TestcontainersConfiguration;
import com.colegioconnect.organizations.entity.Role;

@SpringBootTest(properties = "app.listings.close-cron=-")
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ListingLifecycleFixtures.FixedTime.class})
class ListingLifecycleConcurrencyIntegrationTest extends ListingLifecycleFixtures {
    @Autowired TransactionTemplate transactions;

    @Test
    void waitingExpirySweepRechecksDeadlineAfterOwnerRenews() throws Exception {
        Publisher owner = office();
        UUID id = listing(owner, "PUBLISHED", "JOB", PAST);
        int closed = whileListingLocked(id, lifecycle::closeExpired, () -> {
            assertThat(lifecycle.close(owner.id(), id)).isEqualTo(ListingStatus.CLOSED);
            assertThat(lifecycle.renew(owner.id(), id, FUTURE)).isEqualTo(ListingStatus.PUBLISHED);
        });
        assertThat(closed).isZero();
        assertThat(state(id)).isEqualTo("PUBLISHED");
        assertThat(dates(id)).isEqualTo(new Dates(PAST, FUTURE));
        assertThat(visible()).containsExactly(id);
    }

    @Test
    void waitingExpirySweepPreservesModeratorHide() throws Exception {
        Publisher owner = office();
        UUID mod = activeVerifiedUser("mod@upr.edu", Role.MODERATOR).getId();
        UUID id = listing(owner, "PUBLISHED", "JOB", PAST);
        int closed = whileListingLocked(id, lifecycle::closeExpired,
                () -> assertThat(lifecycle.moderate(mod, id, ListingModeration.HIDE)).isEqualTo(ListingStatus.HIDDEN));
        assertThat(closed).isZero();
        assertThat(state(id)).isEqualTo("HIDDEN");
        assertThat(jdbc.queryForList("SELECT action FROM audit_log WHERE target_id = ?", String.class, id))
                .containsExactly("LISTING_HIDDEN");
    }

    @Test
    void moderatorRoleRevokedWhileWaitingForListingCannotApprove() {
        Publisher owner = office();
        UUID mod = activeVerifiedUser("mod@upr.edu", Role.MODERATOR).getId();
        UUID id = listing(owner, "IN_REVIEW", "JOB", FUTURE);
        assertThatThrownBy(() -> whileListingLocked(id,
                () -> lifecycle.moderate(mod, id, ListingModeration.APPROVE),
                () -> jdbc.update("DELETE FROM role_assignments WHERE user_id = ? AND role = 'MODERATOR'", mod)))
                .isInstanceOfSatisfying(ExecutionException.class, error ->
                        assertThat(error.getCause()).isInstanceOfSatisfying(ResponseStatusException.class,
                                denial -> assertThat(denial.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN)));
        assertThat(state(id)).isEqualTo("IN_REVIEW");
        assertThat(auditEventRepository.count()).isZero();
        assertThat(visible()).isEmpty();
    }

    // Start the second business transaction and observe its actual PostgreSQL lock wait
    // before writing and committing the first transaction.
    private <T> T whileListingLocked(UUID id, Supplier<T> waitingCommand, Runnable beforeCommit) throws Exception {
        try (var worker = Executors.newSingleThreadExecutor()) {
            Future<T> result = transactions.execute(holder -> {
                jdbc.queryForObject("SELECT id FROM listings WHERE id = ? FOR UPDATE", UUID.class, id);
                int holderPid = jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class);
                var workerPid = new CompletableFuture<Integer>();
                Future<T> work = worker.submit(() -> transactions.execute(contender -> {
                    jdbc.execute("SET LOCAL lock_timeout = '15s'");
                    workerPid.complete(jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class));
                    return waitingCommand.get();
                }));
                int blockedPid = workerPid.orTimeout(5, TimeUnit.SECONDS).join();
                await().atMost(Duration.ofSeconds(8)).until(() -> Boolean.TRUE.equals(
                        jdbc.queryForObject("SELECT ? = ANY(pg_blocking_pids(?))", Boolean.class, holderPid, blockedPid)));
                beforeCommit.run();
                return work;
            });
            return result.get(10, TimeUnit.SECONDS);
        }
    }
}
