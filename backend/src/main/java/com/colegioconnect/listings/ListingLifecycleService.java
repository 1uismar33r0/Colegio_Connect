package com.colegioconnect.listings;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.colegioconnect.audit.AuditService;
import com.colegioconnect.audit.AuditAction;
import com.colegioconnect.audit.AuditTargetType;
import com.colegioconnect.audit.ReportThresholdCause;
import com.colegioconnect.security.AuthorizationPolicy;

@Service
@Transactional
public class ListingLifecycleService {
    private final JdbcTemplate jdbc;
    private final DashboardAccess access;
    private final AuthorizationPolicy authorization;
    private final ListingPublicationPolicy trust;
    private final AuditService audit;
    private final Clock clock;

    public ListingLifecycleService(JdbcTemplate jdbc, DashboardAccess access, AuthorizationPolicy authorization,
                                   ListingPublicationPolicy trust, AuditService audit, Clock clock) {
        this.jdbc = jdbc;
        this.access = access;
        this.authorization = authorization;
        this.trust = trust;
        this.audit = audit;
        this.clock = clock;
    }

    public ListingStatus submit(UUID actorId, UUID listingId) {
        LifecycleListing listing = lockPostedListing(actorId, listingId);
        boolean direct = trust.permitsDirectPublication(listing);
        // The flag/membership lock can wait for moderation or revocation. Authorize after the wait.
        requireEligiblePublisher(listing);
        ListingTransition action = direct ? ListingTransition.PUBLISH_TRUSTED : ListingTransition.SUBMIT_FOR_REVIEW;
        return apply(listing, action, listing.deadline());
    }

    public ListingStatus reopenDraft(UUID actorId, UUID listingId) {
        LifecycleListing listing = lockOwned(actorId, listingId);
        return apply(listing, ListingTransition.REOPEN_DRAFT, listing.deadline());
    }

    public ListingStatus close(UUID actorId, UUID listingId) {
        LifecycleListing listing = lockOwned(actorId, listingId);
        return apply(listing, ListingTransition.CLOSE, listing.deadline());
    }

    public ListingStatus renew(UUID actorId, UUID listingId, Instant newDeadline) {
        LifecycleListing listing = lockOwned(actorId, listingId);
        return apply(listing, ListingTransition.RENEW,
                newDeadline == null ? null : newDeadline.truncatedTo(ChronoUnit.MICROS));
    }

    public ListingStatus moderate(UUID actorId, UUID listingId, ListingModeration action) {
        if (actorId == null || !authorization.canModerateUser(actorId)) throw denied();
        LifecycleListing listing = lock(listingId, null);
        if (listing.teamId() != null && (actorId.equals(listing.publisherId()) || Boolean.TRUE.equals(
                jdbc.queryForObject("""
                        SELECT EXISTS (SELECT 1 FROM capstone_team_members
                         WHERE team_id=? AND user_id=? AND alias IS NOT NULL)
                        """, Boolean.class, listing.teamId(), actorId)))) throw denied();
        boolean affectsCompany = (action == ListingModeration.APPROVE || action == ListingModeration.REMOVE)
                && trust.lockCompanyForModeration(listing.organizationId());
        // Revocation or suspension may have committed while this command waited for the row.
        if (!authorization.canModerateUser(actorId)) throw denied();
        if (action == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a moderation action.");
        }
        ListingStatus result = apply(listing, action.transition, listing.deadline());
        if (action == ListingModeration.CLEAR) {
            jdbc.update("""
                    UPDATE listing_reports SET status = 'CLEARED'
                     WHERE listing_id = ? AND status = 'OPEN' AND hold_event_id IS NOT NULL
                    """, listingId);
        }
        if (affectsCompany && action == ListingModeration.APPROVE) trust.creditApproval(listing);
        if (action == ListingModeration.REMOVE) {
            jdbc.update("UPDATE listing_reports SET status = 'RESOLVED' WHERE listing_id = ? AND status = 'OPEN'", listingId);
            if (affectsCompany) trust.resetCompany(listing.organizationId());
            trust.flagForConfirmedViolation(listing.publisherId());
        }
        UUID eventId = audit.record(actorId, action.auditAction, AuditTargetType.LISTING, listingId);
        if (action == ListingModeration.HIDE) {
            jdbc.update("UPDATE listing_reports SET hold_event_id = ? WHERE listing_id = ? AND status = 'OPEN'",
                    eventId, listingId);
        }
        return result;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    Optional<LifecycleListing> lockForDecision(UUID listingId) {
        return findAndLock(listingId, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    UUID hideForReports(LifecycleListing listing, ReportThresholdCause cause) {
        apply(listing, ListingTransition.HIDE, listing.deadline());
        return audit.recordAutomaticHide(listing.id(), cause);
    }

    public void clearPosterFlag(UUID actorId, UUID posterId) {
        if (actorId == null || !authorization.canModerateUser(actorId)) throw denied();
        int cleared = jdbc.update("""
                UPDATE users SET listing_review_required = FALSE WHERE id = ? AND listing_review_required
                """, posterId);
        if (!authorization.canModerateUser(actorId)) throw denied();
        if (cleared == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "No active poster flag to clear.");
        audit.record(actorId, AuditAction.POSTER_FLAG_CLEARED, AuditTargetType.USER, posterId);
    }

    /** PostgreSQL rechecks the status and deadline after waiting for a competing row update. */
    public int closeExpired() {
        return jdbc.update("""
                UPDATE listings SET status = ?
                 WHERE status = ? AND closes_at <= ?
                """, ListingTransition.CLOSE.to.name(), ListingTransition.CLOSE.from.name(),
                Timestamp.from(now()));
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private ListingStatus apply(LifecycleListing listing, ListingTransition action, Instant deadline) {
        ListingStatus target = action.apply(listing.status());
        Instant now = now();
        if (action == ListingTransition.CLEAR && deadline != null && !deadline.isAfter(now)) {
            // Resolve both Figure 4 edges under the row lock. Only CLOSED becomes observable.
            target = ListingTransition.CLOSE.apply(target);
        }
        if (target != ListingStatus.PUBLISHED) {
            setStatus(listing.id(), target);
            return target;
        }
        if (action == ListingTransition.APPROVE || action == ListingTransition.CLEAR) {
            requireEligiblePublisher(listing);
        }
        if (deadline == null || !deadline.isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Publication requires a future deadline.");
        }
        jdbc.update("""
                UPDATE listings SET status = ?, posted_at = COALESCE(posted_at, ?), closes_at = ?
                 WHERE id = ?
                """, target.name(), Timestamp.from(now), Timestamp.from(deadline), listing.id());
        return target;
    }

    private void setStatus(UUID id, ListingStatus target) {
        jdbc.update("UPDATE listings SET status = ? WHERE id = ?", target.name(), id);
    }

    private LifecycleListing lockOwned(UUID actorId, UUID listingId) {
        LifecycleListing listing = lockPostedListing(actorId, listingId);
        requireEligiblePublisher(listing);
        return listing;
    }

    private LifecycleListing lockPostedListing(UUID actorId, UUID listingId) {
        if (actorId == null) throw denied();
        return lock(listingId, actorId);
    }

    private LifecycleListing lock(UUID listingId, UUID requiredPublisher) {
        return findAndLock(listingId, requiredPublisher)
                .orElseThrow(() -> requiredPublisher != null ? denied()
                        : new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found."));
    }

    private Optional<LifecycleListing> findAndLock(UUID listingId, UUID requiredPublisher) {
        return jdbc.query("""
                SELECT id, publisher_user_id, organization_id, capstone_team_id, trust_label,
                       opportunity_type, status, closes_at FROM listings
                 WHERE id = ? AND (CAST(? AS uuid) IS NULL OR publisher_user_id = ?) FOR UPDATE
                """, (rs, row) -> {
                    Timestamp closesAt = rs.getTimestamp("closes_at");
                    return new LifecycleListing(rs.getObject("id", UUID.class),
                            rs.getObject("publisher_user_id", UUID.class), rs.getObject("organization_id", UUID.class),
                            rs.getObject("capstone_team_id", UUID.class), TrustLabel.valueOf(rs.getString("trust_label")),
                            OpportunityType.valueOf(rs.getString("opportunity_type")),
                            ListingStatus.valueOf(rs.getString("status")),
                            closesAt == null ? null : closesAt.toInstant());
                }, listingId, requiredPublisher, requiredPublisher).stream().findFirst();
    }

    private void requireEligiblePublisher(LifecycleListing listing) {
        UUID publisher = listing.publisherId();
        switch (listing.source()) {
            case VERIFIED_UPRM_INSTITUTION -> access.requireOffice(publisher, listing.organizationId());
            case APPROVED_EXTERNAL_COMPANY -> {
                access.requireApprovedCompany(publisher, listing.organizationId());
                if (listing.category() == OpportunityType.RESEARCH_POSITION
                        || listing.category() == OpportunityType.RESEARCH_PARTICIPATION) {
                    throw denied();
                }
            }
            case VERIFIED_STUDENT_PROJECT -> {
                if (!authorization.canActAsStudent(publisher)) throw denied();
                boolean ownsTeam = Boolean.TRUE.equals(jdbc.queryForObject("""
                        SELECT EXISTS (SELECT 1 FROM capstone_teams WHERE id = ? AND owner_user_id = ?)
                        """, Boolean.class, listing.teamId(), publisher));
                if (!ownsTeam) throw denied();
            }
        }
    }

    private ResponseStatusException denied() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "This account cannot perform the listing action.");
    }
}
