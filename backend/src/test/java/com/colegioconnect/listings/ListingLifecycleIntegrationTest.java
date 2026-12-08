package com.colegioconnect.listings;

import static com.colegioconnect.listings.ListingModeration.*;
import static com.colegioconnect.listings.ListingStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpStatus.*;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.web.server.ResponseStatusException;

import com.colegioconnect.TestcontainersConfiguration;
import com.colegioconnect.accounts.entity.User;
import com.colegioconnect.accounts.entity.UserStatus;
import com.colegioconnect.organizations.entity.ApprovalStatus;
import com.colegioconnect.organizations.entity.Role;

@SpringBootTest(properties = "app.listings.close-cron=-")
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ListingLifecycleFixtures.FixedTime.class})
class ListingLifecycleIntegrationTest extends ListingLifecycleFixtures {
    @Test
    void flaggedInstitutionSubmitsToReviewWithoutPublicationDate() {
        Publisher owner = office();
        jdbc.update("UPDATE users SET listing_review_required = TRUE WHERE id = ?", owner.id());
        UUID id = listing(owner, "DRAFT", "JOB", FUTURE);
        assertThat(lifecycle.submit(owner.id(), id)).isEqualTo(IN_REVIEW);
        assertThat(state(id)).isEqualTo("IN_REVIEW");
        assertThat(dates(id).postedAt()).isNull();
        assertThat(visible()).isEmpty();
    }

    @Test
    void figureFourTransitionsUpdateFeedDatesAndModeratorAudit() {
        Publisher owner = company(ApprovalStatus.APPROVED);
        UUID mod = activeVerifiedUser("mod@upr.edu", Role.MODERATOR).getId();
        UUID id = listing(owner, "DRAFT", "JOB", FUTURE);
        assertThat(visible()).isEmpty();

        assertThat(lifecycle.submit(owner.id(), id)).isEqualTo(IN_REVIEW);
        assertThat(lifecycle.moderate(mod, id, REJECT)).isEqualTo(REJECTED);
        assertThat(visible()).isEmpty();
        assertThat(lifecycle.reopenDraft(owner.id(), id)).isEqualTo(DRAFT);
        assertThat(lifecycle.submit(owner.id(), id)).isEqualTo(IN_REVIEW);
        assertThat(lifecycle.moderate(mod, id, APPROVE)).isEqualTo(PUBLISHED);
        assertThat(dates(id)).isEqualTo(new Dates(NOW, FUTURE));
        assertThat(visible()).containsExactly(id);

        assertThat(lifecycle.close(owner.id(), id)).isEqualTo(CLOSED);
        assertThat(visible()).isEmpty();
        Instant newDeadline = FUTURE.plusSeconds(3600);
        assertThat(lifecycle.renew(owner.id(), id, newDeadline)).isEqualTo(PUBLISHED);
        assertThat(dates(id)).isEqualTo(new Dates(NOW, newDeadline));
        assertThat(visible()).containsExactly(id);

        assertThat(lifecycle.moderate(mod, id, HIDE)).isEqualTo(HIDDEN);
        assertThat(visible()).isEmpty();
        assertThat(lifecycle.moderate(mod, id, CLEAR)).isEqualTo(PUBLISHED);
        assertThat(dates(id)).isEqualTo(new Dates(NOW, newDeadline));
        assertThat(visible()).containsExactly(id);
        assertThat(lifecycle.moderate(mod, id, HIDE)).isEqualTo(HIDDEN);
        assertThat(lifecycle.moderate(mod, id, REMOVE)).isEqualTo(REMOVED);
        assertThat(state(id)).isEqualTo("REMOVED");
        assertThat(visible()).isEmpty();

        assertThat(jdbc.queryForList("""
                SELECT action FROM audit_log WHERE actor_id = ? AND target_id = ? AND target_type = 'LISTING'
                """, String.class, mod, id)).containsExactlyInAnyOrder("LISTING_REJECTED", "LISTING_APPROVED",
                        "LISTING_HIDDEN", "LISTING_CLEARED", "LISTING_HIDDEN", "LISTING_REMOVED");
        assertThat(auditEventRepository.count()).isEqualTo(6);
    }

    @Test
    void eachCommandRejectsEveryOtherStartingStateWithoutAuditingOrChangingDates() {
        Publisher owner = office();
        UUID mod = activeVerifiedUser("mod@upr.edu", Role.MODERATOR).getId();
        for (ListingStatus from : EnumSet.allOf(ListingStatus.class)) {
            UUID id = listing(owner, from.name(), "JOB", FUTURE);
            Dates before = dates(id);
            if (from != DRAFT) expectStatus(CONFLICT, () -> lifecycle.submit(owner.id(), id));
            if (from != REJECTED) expectStatus(CONFLICT, () -> lifecycle.reopenDraft(owner.id(), id));
            if (from != PUBLISHED) expectStatus(CONFLICT, () -> lifecycle.close(owner.id(), id));
            if (from != CLOSED) expectStatus(CONFLICT, () -> lifecycle.renew(owner.id(), id, FUTURE));
            if (from != IN_REVIEW) {
                expectStatus(CONFLICT, () -> lifecycle.moderate(mod, id, APPROVE));
                expectStatus(CONFLICT, () -> lifecycle.moderate(mod, id, REJECT));
            }
            if (from != PUBLISHED) expectStatus(CONFLICT, () -> lifecycle.moderate(mod, id, HIDE));
            if (from != HIDDEN) {
                expectStatus(CONFLICT, () -> lifecycle.moderate(mod, id, CLEAR));
                expectStatus(CONFLICT, () -> lifecycle.moderate(mod, id, REMOVE));
            }
            assertThat(state(id)).isEqualTo(from.name());
            assertThat(dates(id)).isEqualTo(before);
        }
        assertThat(auditEventRepository.count()).isZero();
    }

    @Test
    void expiryUsesInclusiveDeadlineOnlyOnPublishedAndCanRunTwice() {
        Publisher owner = office();
        UUID atDeadline = listing(owner, "PUBLISHED", "JOB", NOW);
        UUID overdue = listing(owner, "PUBLISHED", "JOB", PAST);
        UUID future = listing(owner, "PUBLISHED", "JOB", NOW.plusMillis(1));
        UUID pending = listing(owner, "IN_REVIEW", "JOB", PAST);
        UUID hidden = listing(owner, "HIDDEN", "JOB", PAST);
        assertThat(visible()).containsExactly(future);

        assertThat(lifecycle.closeExpired()).isEqualTo(2);
        assertThat(lifecycle.closeExpired()).isZero();
        assertThat(state(atDeadline)).isEqualTo("CLOSED");
        assertThat(state(overdue)).isEqualTo("CLOSED");
        assertThat(state(future)).isEqualTo("PUBLISHED");
        assertThat(state(pending)).isEqualTo("IN_REVIEW");
        assertThat(state(hidden)).isEqualTo("HIDDEN");
        assertThat(visible()).containsExactly(future);
    }

    @Test
    void clearanceAtDeadlineClosesListingAndPreservesOriginalDates() {
        Publisher owner = office();
        UUID mod = activeVerifiedUser("mod@upr.edu", Role.MODERATOR).getId();
        UUID id = listing(owner, "HIDDEN", "JOB", NOW);
        assertThat(lifecycle.moderate(mod, id, CLEAR)).isEqualTo(CLOSED);
        assertThat(state(id)).isEqualTo("CLOSED");
        assertThat(dates(id)).isEqualTo(new Dates(PAST, NOW));
        assertThat(visible()).isEmpty();
        assertThat(jdbc.queryForList("SELECT action FROM audit_log WHERE target_id = ? AND actor_id = ?",
                String.class, id, mod)).containsExactly("LISTING_CLEARED");
    }

    @Test
    void moderatorCanClearExpiredListingAfterPublisherLosesMembership() {
        Publisher poster = office();
        UUID moderator = activeVerifiedUser("mod@upr.edu", Role.MODERATOR).getId();
        User colleague = activeVerifiedUser("replacement@upr.edu");
        assign(colleague, Role.INSTITUTIONAL, poster.org());
        UUID expired = listing(poster, "HIDDEN", "JOB", NOW.minusSeconds(1));
        UUID unexpired = listing(poster, "HIDDEN", "JOB", FUTURE);
        jdbc.update("DELETE FROM role_assignments WHERE user_id = ? AND organization_id = ?",
                poster.id(), poster.org().getId());

        expectStatus(FORBIDDEN, () -> lifecycle.moderate(colleague.getId(), expired, CLEAR));
        expectStatus(FORBIDDEN, () -> lifecycle.moderate(moderator, unexpired, CLEAR));
        assertThat(state(unexpired)).isEqualTo("HIDDEN");
        assertThat(lifecycle.moderate(moderator, expired, CLEAR)).isEqualTo(CLOSED);
        assertThat(state(expired)).isEqualTo("CLOSED");
        assertThat(dates(expired)).isEqualTo(new Dates(PAST, NOW.minusSeconds(1)));
        expectStatus(FORBIDDEN, () -> lifecycle.renew(poster.id(), expired, FUTURE));
        expectStatus(FORBIDDEN, () -> lifecycle.renew(colleague.getId(), expired, FUTURE));
        assertThat(visible()).isEmpty();
        assertThat(jdbc.queryForList("""
                SELECT action FROM audit_log WHERE actor_id = ? AND target_type = 'LISTING' AND target_id = ?
                   AND occurred_at IS NOT NULL
                """, String.class, moderator, expired)).containsExactly("LISTING_CLEARED");
        assertThat(auditEventRepository.count()).isOne();
    }

    @Test
    void publicationAndRenewalRequireFutureDeadlines() {
        Publisher owner = office();
        UUID mod = activeVerifiedUser("mod@upr.edu", Role.MODERATOR).getId();
        UUID closed = listing(owner, "CLOSED", "JOB", PAST);
        for (Instant invalid : new Instant[] {null, PAST, NOW}) {
            UUID review = listing(owner, "IN_REVIEW", "JOB", invalid);
            assertThatThrownBy(() -> lifecycle.moderate(mod, review, APPROVE))
                    .isInstanceOfSatisfying(ResponseStatusException.class,
                            error -> assertThat(error.getStatusCode().is4xxClientError()).isTrue());
            assertThatThrownBy(() -> lifecycle.renew(owner.id(), closed, invalid))
                    .isInstanceOfSatisfying(ResponseStatusException.class,
                            error -> assertThat(error.getStatusCode().is4xxClientError()).isTrue());
            assertThat(state(review)).isEqualTo("IN_REVIEW");
            assertThat(state(closed)).isEqualTo("CLOSED");
            assertThat(dates(closed)).isEqualTo(new Dates(PAST, PAST));
        }
        assertThat(auditEventRepository.count()).isZero();
    }

    @Test
    void ownerAndModeratorCommandsRecheckPersistedIdentityAndAuthority() {
        Publisher owner = office();
        User colleague = activeVerifiedUser("colleague@upr.edu");
        assign(colleague, Role.INSTITUTIONAL, owner.org());
        User mod = activeVerifiedUser("mod@upr.edu", Role.MODERATOR);
        UUID draft = listing(owner, "DRAFT", "JOB", FUTURE);
        UUID pending = listing(owner, "IN_REVIEW", "JOB", FUTURE);
        UUID published = listing(owner, "PUBLISHED", "JOB", FUTURE);
        UUID closed = listing(owner, "CLOSED", "JOB", FUTURE);
        UUID rejected = listing(owner, "REJECTED", "JOB", FUTURE);
        expectStatus(FORBIDDEN, () -> lifecycle.submit(colleague.getId(), draft));
        expectStatus(FORBIDDEN, () -> lifecycle.close(colleague.getId(), published));
        expectStatus(FORBIDDEN, () -> lifecycle.renew(colleague.getId(), closed, FUTURE));
        expectStatus(FORBIDDEN, () -> lifecycle.reopenDraft(colleague.getId(), rejected));
        expectStatus(FORBIDDEN, () -> lifecycle.moderate(owner.id(), pending, APPROVE));
        UUID missing = UUID.randomUUID();
        expectStatus(FORBIDDEN, () -> lifecycle.submit(owner.id(), missing));
        expectStatus(FORBIDDEN, () -> lifecycle.reopenDraft(owner.id(), missing));
        expectStatus(FORBIDDEN, () -> lifecycle.close(owner.id(), missing));
        expectStatus(FORBIDDEN, () -> lifecycle.renew(owner.id(), missing, FUTURE));
        expectStatus(FORBIDDEN, () -> lifecycle.moderate(owner.id(), missing, APPROVE));
        expectStatus(NOT_FOUND, () -> lifecycle.moderate(mod.getId(), missing, APPROVE));

        mod.setStatus(UserStatus.SUSPENDED);
        userRepository.saveAndFlush(mod);
        expectStatus(FORBIDDEN, () -> lifecycle.moderate(mod.getId(), pending, APPROVE));
        mod.setStatus(UserStatus.ACTIVE);
        mod.setEmailVerified(false);
        userRepository.saveAndFlush(mod);
        expectStatus(FORBIDDEN, () -> lifecycle.moderate(mod.getId(), pending, APPROVE));
        assertThat(state(pending)).isEqualTo("IN_REVIEW");

        jdbc.update("DELETE FROM role_assignments WHERE user_id = ? AND role = 'INSTITUTIONAL'", owner.id());
        expectStatus(FORBIDDEN, () -> lifecycle.submit(owner.id(), draft));
        expectStatus(FORBIDDEN, () -> lifecycle.renew(owner.id(), closed, FUTURE));
        assertThat(state(draft)).isEqualTo("DRAFT");
        assertThat(state(closed)).isEqualTo("CLOSED");
        assertThat(auditEventRepository.count()).isZero();
    }

    @Test
    void moderatorCannotPublishOnBehalfOfIneligiblePublisher() {
        Publisher owner = company(ApprovalStatus.APPROVED);
        UUID mod = activeVerifiedUser("mod@upr.edu", Role.MODERATOR).getId();
        UUID review = listing(owner, "IN_REVIEW", "JOB", FUTURE);
        UUID hidden = listing(owner, "HIDDEN", "JOB", FUTURE);
        UUID research = listing(owner, "DRAFT", "RESEARCH_POSITION", FUTURE);
        UUID participation = listing(owner, "DRAFT", "RESEARCH_PARTICIPATION", FUTURE);
        expectStatus(FORBIDDEN, () -> lifecycle.submit(owner.id(), research));
        expectStatus(FORBIDDEN, () -> lifecycle.submit(owner.id(), participation));

        owner.org().setApprovalStatus(ApprovalStatus.PENDING);
        organizationRepository.saveAndFlush(owner.org());
        expectStatus(FORBIDDEN, () -> lifecycle.moderate(mod, review, APPROVE));
        expectStatus(FORBIDDEN, () -> lifecycle.moderate(mod, hidden, CLEAR));
        assertThat(state(review)).isEqualTo("IN_REVIEW");
        assertThat(state(hidden)).isEqualTo("HIDDEN");
        assertThat(auditEventRepository.count()).isZero();
    }

    @Test
    void teamOwnershipTransferDoesNotTransferListingWriteAccess() {
        Publisher owner = student();
        UUID id = listing(owner, "DRAFT", "CAPSTONE", FUTURE);
        UUID published = listing(owner, "PUBLISHED", "CAPSTONE", FUTURE);
        UUID closed = listing(owner, "CLOSED", "CAPSTONE", PAST);
        assertThat(visible()).containsExactly(published);
        User other = activeVerifiedUser("other.student@upr.edu", Role.STUDENT);
        jdbc.update("UPDATE capstone_teams SET owner_user_id = ? WHERE id = ?", other.getId(), owner.team());
        for (UUID actor : List.of(owner.id(), other.getId())) {
            expectStatus(FORBIDDEN, () -> lifecycle.submit(actor, id));
            expectStatus(FORBIDDEN, () -> lifecycle.close(actor, published));
            expectStatus(FORBIDDEN, () -> lifecycle.renew(actor, closed, FUTURE));
        }
        assertThat(state(id)).isEqualTo("DRAFT");
        assertThat(state(published)).isEqualTo("PUBLISHED");
        assertThat(state(closed)).isEqualTo("CLOSED");
        assertThat(visible()).isEmpty();
    }

    @Test
    void openReportDoesNotSupplyAnAutomaticModerationDecision() {
        Publisher owner = office();
        UUID id = listing(owner, "PUBLISHED", "JOB", FUTURE);
        UUID reporter = activeVerifiedUser("reporter@upr.edu", Role.STUDENT).getId();
        jdbc.update("""
                INSERT INTO listing_reports (listing_id, reporter_user_id, detail, status)
                VALUES (?, ?, 'Synthetic report', 'OPEN')
                """, id, reporter);
        assertThat(lifecycle.closeExpired()).isZero();
        assertThat(state(id)).isEqualTo("PUBLISHED");
        assertThat(visible()).containsExactly(id);
        assertThat(auditEventRepository.count()).isZero();
    }

    @Test
    void competingDecisionsCommitExactlyOneResultAndMatchingAudit() throws Exception {
        Publisher owner = office();
        UUID mod = activeVerifiedUser("mod@upr.edu", Role.MODERATOR).getId();
        UUID id = listing(owner, "IN_REVIEW", "JOB", FUTURE);
        CyclicBarrier start = new CyclicBarrier(2);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var approval = workers.submit(decideTogether(start, mod, id, APPROVE));
            var rejection = workers.submit(decideTogether(start, mod, id, REJECT));
            String approveResult = approval.get(15, TimeUnit.SECONDS);
            String rejectResult = rejection.get(15, TimeUnit.SECONDS);
            String finalState = state(id);
            assertThat(finalState).isIn("PUBLISHED", "REJECTED");
            assertThat(List.of(approveResult, rejectResult)).containsExactlyInAnyOrder(finalState, "CONFLICT");
            String audit = finalState.equals("PUBLISHED") ? "LISTING_APPROVED" : "LISTING_REJECTED";
            assertThat(jdbc.queryForList("SELECT action FROM audit_log WHERE target_id = ? AND actor_id = ?",
                    String.class, id, mod)).containsExactly(audit);
        }
    }

    private Callable<String> decideTogether(CyclicBarrier start, UUID mod, UUID id, ListingModeration command) {
        return () -> {
            start.await(5, TimeUnit.SECONDS);
            try {
                return lifecycle.moderate(mod, id, command).name();
            } catch (ResponseStatusException error) {
                assertThat(error.getStatusCode()).isEqualTo(CONFLICT);
                return "CONFLICT";
            }
        };
    }

    @Test
    void auditConstraintFailureRollsBackModerationAndVisibility() {
        Publisher owner = office();
        UUID mod = activeVerifiedUser("mod@upr.edu", Role.MODERATOR).getId();
        UUID id = listing(owner, "PUBLISHED", "JOB", FUTURE);
        UUID expired = listing(owner, "HIDDEN", "JOB", PAST);
        jdbc.execute("""
                ALTER TABLE audit_log ADD CONSTRAINT synthetic_audit_failure
                CHECK (action NOT IN ('LISTING_HIDDEN', 'LISTING_CLEARED', 'LISTING_REMOVED'))
                """);
        try {
            assertThatThrownBy(() -> lifecycle.moderate(mod, id, HIDE))
                    .hasRootCauseInstanceOf(java.sql.SQLException.class);
            assertThat(state(id)).isEqualTo("PUBLISHED");
            assertThatThrownBy(() -> lifecycle.moderate(mod, expired, CLEAR))
                    .hasRootCauseInstanceOf(java.sql.SQLException.class);
            assertThat(state(expired)).isEqualTo("HIDDEN");
            assertThatThrownBy(() -> lifecycle.moderate(mod, expired, REMOVE))
                    .hasRootCauseInstanceOf(java.sql.SQLException.class);
            assertThat(state(expired)).isEqualTo("HIDDEN");
            assertThat(jdbc.queryForObject("SELECT listing_review_required FROM users WHERE id = ?",
                    Boolean.class, owner.id())).isFalse();
            assertThat(visible()).containsExactly(id);
            assertThat(auditEventRepository.count()).isZero();
        } finally {
            jdbc.execute("ALTER TABLE audit_log DROP CONSTRAINT synthetic_audit_failure");
        }
    }
}
