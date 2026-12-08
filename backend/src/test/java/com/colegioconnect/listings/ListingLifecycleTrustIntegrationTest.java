package com.colegioconnect.listings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static com.colegioconnect.listings.ListingModeration.*;
import static com.colegioconnect.listings.ListingStatus.*;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.colegioconnect.TestcontainersConfiguration;
import com.colegioconnect.organizations.entity.ApprovalStatus;
import com.colegioconnect.organizations.entity.OrgType;
import com.colegioconnect.organizations.entity.Role;

@SpringBootTest(properties = "app.listings.close-cron=-")
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ListingLifecycleFixtures.FixedTime.class})
class ListingLifecycleTrustIntegrationTest extends ListingLifecycleFixtures {
    @Autowired TransactionTemplate transactions;

    @Test
    void authorizedInstitutionPublishesUntilFlaggedForAConfirmedViolation() {
        Publisher poster = office();
        UUID moderator = activeVerifiedUser("moderator@upr.edu", Role.MODERATOR).getId();
        UUID original = listing(poster, "DRAFT", "JOB", FUTURE);
        assertThat(lifecycle.submit(poster.id(), original)).isEqualTo(PUBLISHED);
        assertThat(dates(original)).isEqualTo(new Dates(NOW, FUTURE));
        assertThat(visible()).containsExactly(original);
        lifecycle.moderate(moderator, original, HIDE);
        UUID beforeConfirmation = listing(poster, "DRAFT", "JOB", FUTURE);
        assertThat(lifecycle.submit(poster.id(), beforeConfirmation)).isEqualTo(PUBLISHED);
        lifecycle.moderate(moderator, original, REMOVE);

        UUID next = listing(poster, "DRAFT", "JOB", FUTURE);
        assertThat(lifecycle.submit(poster.id(), next)).isEqualTo(IN_REVIEW);
        assertThat(state(next)).isEqualTo("IN_REVIEW");
        assertThat(visible()).containsExactly(beforeConfirmation);
        var colleague = activeVerifiedUser("colleague@upr.edu");
        assign(colleague, Role.INSTITUTIONAL, poster.org());
        Publisher other = new Publisher(colleague, poster.org(), null, poster.trustLabel());
        UUID independent = listing(other, "DRAFT", "JOB", FUTURE);
        assertThat(lifecycle.submit(other.id(), independent)).isEqualTo(PUBLISHED);
    }

    @Test
    void displayMetadataCannotGrantPublisherRights() {
        Publisher pending = company(ApprovalStatus.PENDING);
        UUID id = listing(pending, "DRAFT", "JOB", FUTURE);
        expectStatus(HttpStatus.FORBIDDEN, () -> lifecycle.submit(pending.id(), id));
        pending.org().setApprovalStatus(ApprovalStatus.APPROVED);
        organizationRepository.saveAndFlush(pending.org());
        jdbc.update("UPDATE listings SET trust_label = 'VERIFIED_UPRM_INSTITUTION' WHERE id = ?", id);
        expectStatus(HttpStatus.FORBIDDEN, () -> lifecycle.submit(pending.id(), id));
        assertThat(state(id)).isEqualTo("DRAFT");
        assertThat(visible()).isEmpty();
    }

    @Test
    void withdrawnCompanyApprovalOverridesAnAlreadyLoadedOrganization() {
        Publisher company = company(ApprovalStatus.APPROVED);
        UUID draft = listing(company, "DRAFT", "JOB", FUTURE);
        expectStatus(HttpStatus.FORBIDDEN, () -> transactions.executeWithoutResult(tx -> {
            organizationRepository.findById(company.org().getId()).orElseThrow();
            jdbc.update("UPDATE organizations SET approval_status = 'REJECTED' WHERE id = ?", company.org().getId());
            lifecycle.submit(company.id(), draft);
        }));
        assertThat(state(draft)).isEqualTo("DRAFT");
    }

    @Test
    void companyStaysInReviewEvenAfterADistinctApprovedListing() {
        Publisher poster = company(ApprovalStatus.APPROVED);
        UUID first = listing(poster, "DRAFT", "JOB", FUTURE);
        UUID second = listing(poster, "DRAFT", "JOB", FUTURE);
        assertThat(lifecycle.submit(poster.id(), first)).isEqualTo(IN_REVIEW);
        assertThat(visible()).isEmpty();
        UUID moderator = activeVerifiedUser("moderator@upr.edu", Role.MODERATOR).getId();
        lifecycle.moderate(moderator, first, APPROVE);
        assertThat(lifecycle.submit(poster.id(), second)).isEqualTo(IN_REVIEW);
        assertThat(visible()).containsExactly(first);
    }

    @Test
    void thirdDistinctModeratedPublicationUnlocksCompanySubmissions() {
        Publisher poster = company(ApprovalStatus.APPROVED);
        UUID mod = activeVerifiedUser("mod@upr.edu", Role.MODERATOR).getId();
        UUID first = listing(poster, "DRAFT", "JOB", FUTURE);
        assertThat(lifecycle.submit(poster.id(), first)).isEqualTo(IN_REVIEW);
        lifecycle.moderate(mod, first, REJECT);
        lifecycle.reopenDraft(poster.id(), first);
        assertThat(lifecycle.submit(poster.id(), first)).isEqualTo(IN_REVIEW);
        lifecycle.moderate(mod, first, APPROVE);
        expectStatus(HttpStatus.CONFLICT, () -> lifecycle.moderate(mod, first, APPROVE));
        lifecycle.close(poster.id(), first);
        lifecycle.renew(poster.id(), first, FUTURE);
        lifecycle.moderate(mod, first, HIDE);
        lifecycle.moderate(mod, first, CLEAR);
        for (int i = 0; i < 2; i++) {
            UUID next = listing(poster, "DRAFT", "JOB", FUTURE);
            assertThat(lifecycle.submit(poster.id(), next)).isEqualTo(IN_REVIEW);
            lifecycle.moderate(mod, next, APPROVE);
        }
        jdbc.update("INSERT INTO listing_reports (listing_id, reporter_user_id, detail, status) "
                + "VALUES (?, ?, 'Synthetic report', 'OPEN')", first, mod);
        UUID direct = listing(poster, "DRAFT", "JOB", FUTURE);
        assertThat(lifecycle.submit(poster.id(), direct)).isEqualTo(PUBLISHED);
        assertThat(visible()).contains(direct);
    }

    @Test
    void resetIsCompanyScopedAndPosterMustBeClearedSeparatelyAcrossMemberships() {
        Publisher responsible = company(ApprovalStatus.APPROVED);
        Publisher colleague = companyMember("colleague@example.com", responsible.org());
        var otherCompany = organization("Other company",
                OrgType.EXTERNAL_COMPANY, ApprovalStatus.APPROVED);
        assign(responsible.user(), Role.COMPANY, otherCompany);
        Publisher elsewhere = new Publisher(responsible.user(), otherCompany, null, responsible.trustLabel());
        UUID mod = activeVerifiedUser("mod@upr.edu", Role.MODERATOR).getId();
        UUID violation = approveNewListing(responsible, mod);
        approveNewListing(colleague, mod);
        approveNewListing(colleague, mod);
        for (int i = 0; i < 3; i++) approveNewListing(elsewhere, mod);
        assertThat(submitNew(colleague)).isEqualTo(PUBLISHED);
        lifecycle.moderate(mod, violation, HIDE);
        lifecycle.moderate(mod, violation, REMOVE);
        assertThat(submitNew(elsewhere)).isEqualTo(IN_REVIEW);
        expectStatus(HttpStatus.FORBIDDEN, () -> lifecycle.clearPosterFlag(colleague.id(), responsible.id()));
        for (int i = 0; i < 3; i++) approveNewListing(colleague, mod);
        assertThat(submitNew(colleague)).isEqualTo(PUBLISHED);
        assertThat(submitNew(responsible)).isEqualTo(IN_REVIEW);
        transactions.executeWithoutResult(tx -> {
            lifecycle.clearPosterFlag(mod, responsible.id());
            tx.setRollbackOnly();
        });
        assertThat(submitNew(responsible)).isEqualTo(IN_REVIEW);
        lifecycle.clearPosterFlag(mod, responsible.id());
        expectStatus(HttpStatus.CONFLICT, () -> lifecycle.clearPosterFlag(mod, responsible.id()));
        assertThat(jdbc.queryForList("SELECT actor_id FROM audit_log WHERE action = 'POSTER_FLAG_CLEARED' "
                + "AND target_type = 'USER' AND target_id = ?", UUID.class, responsible.id())).containsExactly(mod);
        assertThat(submitNew(responsible)).isEqualTo(PUBLISHED);
        assertThat(submitNew(elsewhere)).isEqualTo(PUBLISHED);
    }

    private ListingStatus submitNew(Publisher poster) {
        return lifecycle.submit(poster.id(), listing(poster, "DRAFT", "JOB", FUTURE));
    }

    @Test
    void verifiedStudentProjectRequiresReview() {
        Publisher owner = student();
        UUID id = listing(owner, "DRAFT", "CAPSTONE", FUTURE);
        assertThat(lifecycle.submit(owner.id(), id)).isEqualTo(ListingStatus.IN_REVIEW);
        assertThat(state(id)).isEqualTo("IN_REVIEW");
        assertThat(visible()).isEmpty();
    }

    @Test
    void institutionalDirectPublicationRequiresAFutureDeadline() {
        Publisher owner = office();
        UUID id = listing(owner, "DRAFT", "JOB", NOW);
        assertThatThrownBy(() -> lifecycle.submit(owner.id(), id))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().is4xxClientError()).isTrue());
        assertThat(state(id)).isEqualTo("DRAFT");
        assertThat(visible()).isEmpty();
    }
}
