package com.colegioconnect.listings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.colegioconnect.accounts.entity.AccountType;
import com.colegioconnect.accounts.entity.User;
import com.colegioconnect.organizations.entity.ApprovalStatus;
import com.colegioconnect.organizations.entity.OrgType;
import com.colegioconnect.organizations.entity.Organization;
import com.colegioconnect.organizations.entity.Role;
import com.colegioconnect.security.NegativeAuthorizationTestHarness;

abstract class ListingLifecycleFixtures extends NegativeAuthorizationTestHarness {
    static final Instant NOW = Instant.parse("2026-12-08T14:00:00Z");
    static final Instant FUTURE = NOW.plusSeconds(3600);
    static final Instant PAST = NOW.minusSeconds(3600);

    @TestConfiguration
    static class FixedTime {
        @Bean @Primary Clock lifecycleTestClock() { return Clock.fixed(NOW, ZoneOffset.UTC); }
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired ListingLifecycleService lifecycle;
    @Autowired DiscoveryFeedService feed;

    record Publisher(User user, Organization org, UUID team, String trustLabel) {
        UUID id() { return user.getId(); }
    }

    @AfterEach
    void clearListings() {
        jdbc.update("DELETE FROM listing_reports");
        jdbc.update("DELETE FROM listings");
        jdbc.update("DELETE FROM capstone_teams");
    }

    Publisher office() {
        User user = activeVerifiedUser("office@upr.edu");
        Organization org = organization(ApprovalStatus.APPROVED);
        assign(user, Role.INSTITUTIONAL, org);
        return new Publisher(user, org, null, "VERIFIED_UPRM_INSTITUTION");
    }

    Publisher company(ApprovalStatus status) {
        return companyMember("company@example.com", organization("Synthetic company", OrgType.EXTERNAL_COMPANY, status));
    }

    Publisher companyMember(String email, Organization org) {
        User user = new User(email, passwordEncoder.encode(TEST_PASSWORD),
                AccountType.EXTERNAL_ORGANIZATION);
        user.setEmailVerified(true);
        userRepository.saveAndFlush(user);
        assign(user, Role.COMPANY, org);
        return new Publisher(user, org, null, "APPROVED_EXTERNAL_COMPANY");
    }

    UUID approveNewListing(Publisher owner, UUID moderator) {
        UUID draft = listing(owner, "DRAFT", "JOB", FUTURE);
        assertThat(lifecycle.submit(owner.id(), draft)).isEqualTo(ListingStatus.IN_REVIEW);
        assertThat(lifecycle.moderate(moderator, draft, ListingModeration.APPROVE)).isEqualTo(ListingStatus.PUBLISHED);
        return draft;
    }

    Publisher student() {
        User user = activeVerifiedUser("team.owner@upr.edu", Role.STUDENT);
        UUID team = UUID.randomUUID();
        jdbc.update("INSERT INTO capstone_teams (id, name, owner_user_id) VALUES (?, 'Synthetic team', ?)",
                team, user.getId());
        return new Publisher(user, null, team, "VERIFIED_STUDENT_PROJECT");
    }

    UUID listing(Publisher publisher, String state, String category, Instant closesAt) {
        UUID id = UUID.randomUUID();
        Timestamp posted = switch (state) {
            case "PUBLISHED", "CLOSED", "HIDDEN", "REMOVED" -> Timestamp.from(PAST);
            default -> null;
        };
        jdbc.update("""
                INSERT INTO listings (id, publisher_user_id, organization_id, capstone_team_id,
                    title, summary, opportunity_type, trust_label, status, posted_at, closes_at)
                VALUES (?, ?, ?, ?, 'Synthetic listing', 'Synthetic summary', ?, ?, ?, ?, ?)
                """, id, publisher.id(), publisher.org() == null ? null : publisher.org().getId(),
                publisher.team(), category, publisher.trustLabel(), state, posted,
                closesAt == null ? null : Timestamp.from(closesAt));
        return id;
    }

    String state(UUID listing) {
        return jdbc.queryForObject("SELECT status FROM listings WHERE id = ?", String.class, listing);
    }

    record Dates(Instant postedAt, Instant closesAt) {}

    Dates dates(UUID listing) {
        return jdbc.queryForObject("SELECT posted_at, closes_at FROM listings WHERE id = ?", (rs, row) -> {
            Timestamp posted = rs.getTimestamp("posted_at");
            Timestamp closes = rs.getTimestamp("closes_at");
            return new Dates(posted == null ? null : posted.toInstant(), closes == null ? null : closes.toInstant());
        }, listing);
    }

    List<UUID> visible() {
        return feed.find(null, null, null, null, null, 0, 100).stream().map(FeedItem::id).toList();
    }

    static void expectStatus(HttpStatus expected, ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getStatusCode()).isEqualTo(expected));
    }
}
