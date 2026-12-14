package com.colegioconnect.organizations;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.colegioconnect.TestcontainersConfiguration;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class FlywayUpgradeIntegrationTest {

    @Autowired private DataSource dataSource;

    @Test
    void v5IdentityAndAuditDataSurvivesDashboardAndLifecycleMigrations() {
        String schema = "upgrade_" + UUID.randomUUID().toString().replace("-", "");
        flyway(schema, MigrationVersion.fromVersion("5")).migrate();

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID actorId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        UUID moderatorAssignmentId = UUID.randomUUID();
        UUID companyAssignmentId = UUID.randomUUID();
        jdbc.update("INSERT INTO " + schema + ".users "
                        + "(id, email, password_hash, account_type, email_verified, status) "
                        + "VALUES (?, 'upgrade@upr.edu', 'synthetic-hash', 'UPRM_MEMBER', TRUE, 'ACTIVE')",
                actorId);
        jdbc.update("INSERT INTO " + schema + ".organizations "
                        + "(id, name, org_type, approval_status) "
                        + "VALUES (?, 'Synthetic company', 'EXTERNAL_COMPANY', 'PENDING')",
                companyId);
        jdbc.update("INSERT INTO " + schema + ".role_assignments "
                        + "(id, user_id, role) VALUES (?, ?, 'MODERATOR')",
                moderatorAssignmentId, actorId);
        jdbc.update("INSERT INTO " + schema + ".role_assignments "
                        + "(id, user_id, role, organization_id) VALUES (?, ?, 'COMPANY', ?)",
                companyAssignmentId, actorId, companyId);

        UUID auditId = UUID.randomUUID();
        jdbc.update("INSERT INTO " + schema + ".audit_log "
                        + "(id, actor_id, action, target_type, target_id) "
                        + "VALUES (?, ?, 'ORGANIZATION_APPROVED', 'ORGANIZATION', ?)",
                auditId, actorId, companyId);

        flyway(schema, null).migrate();

        Map<UUID, String> roles = jdbc.query(
                "SELECT id, role FROM " + schema + ".role_assignments",
                resultSet -> {
                    java.util.HashMap<UUID, String> found = new java.util.HashMap<>();
                    while (resultSet.next()) {
                        found.put(resultSet.getObject("id", UUID.class), resultSet.getString("role"));
                    }
                    return found;
                });
        // The existing assignments survive; V19 only adds the Student role for the verified UPRM member.
        assertThat(roles).containsAllEntriesOf(Map.of(
                moderatorAssignmentId, "MODERATOR", companyAssignmentId, "COMPANY"));
        assertThat(roles.values()).containsExactlyInAnyOrder("MODERATOR", "COMPANY", "STUDENT");
        assertThat(jdbc.queryForObject(
                "SELECT approval_status FROM " + schema + ".organizations WHERE id = ?",
                String.class, companyId)).isEqualTo("PENDING");
        assertThat(jdbc.queryForObject(
                "SELECT decision_reason FROM " + schema + ".organizations WHERE id = ?",
                String.class, companyId)).isNull();
        assertThat(jdbc.queryForObject(
                "SELECT version FROM " + schema + ".flyway_schema_history "
                        + "WHERE success = TRUE ORDER BY installed_rank DESC LIMIT 1",
                String.class)).isEqualTo("19");
        assertThat(jdbc.queryForObject(
                "SELECT review_received_at FROM " + schema + ".organizations WHERE id = ?",
                java.time.OffsetDateTime.class, companyId)).isNull();
        for (String table : new String[] {"listings", "saved_listings", "listing_responses",
                "listing_reports", "company_application_owners", "capstone_teams"}) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + schema + "." + table,
                    Integer.class)).as(table).isZero();
        }

        assertThat(jdbc.queryForObject(
                "SELECT action FROM " + schema + ".audit_log WHERE id = ?",
                String.class, auditId)).isEqualTo("ORGANIZATION_APPROVED");
        assertThat(jdbc.queryForObject("SELECT actor_kind FROM " + schema + ".audit_log WHERE id = ? AND actor_id = ?",
                String.class, auditId, actorId)).isEqualTo("USER");
    }

    @Test
    void upgradeRestoresPosterFlagsAndOnlyDistinctApprovalsAfterTheLastCompanyRemoval() {
        String schema = "upgrade_" + UUID.randomUUID().toString().replace("-", "");
        flyway(schema, MigrationVersion.fromVersion("9")).migrate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID removedPoster = UUID.randomUUID();
        UUID hiddenPoster = UUID.randomUUID();
        UUID reportedPoster = UUID.randomUUID();
        for (UUID poster : new UUID[] {removedPoster, hiddenPoster, reportedPoster}) {
            jdbc.update("INSERT INTO " + schema + ".users "
                            + "(id, email, password_hash, account_type, email_verified) "
                            + "VALUES (?, ?, 'synthetic-hash', 'EXTERNAL_ORGANIZATION', TRUE)",
                    poster, poster + "@example.com");
        }
        UUID company = UUID.randomUUID();
        jdbc.update("INSERT INTO " + schema + ".organizations (id, name, org_type, approval_status) "
                + "VALUES (?, 'Synthetic shared company', 'EXTERNAL_COMPANY', 'APPROVED')", company);
        String insertListing = "INSERT INTO " + schema + ".listings (id, publisher_user_id, "
                + "organization_id, title, summary, opportunity_type, trust_label, status, posted_at, closes_at) "
                + "VALUES (?, ?, ?, ?, 'Synthetic summary', 'JOB', 'APPROVED_EXTERNAL_COMPANY', ?, "
                + "CURRENT_TIMESTAMP, CURRENT_TIMESTAMP + INTERVAL '1 day')";
        UUID removed = UUID.randomUUID();
        jdbc.update(insertListing, removed, removedPoster, company, "Removed job", "REMOVED");
        jdbc.update(insertListing, UUID.randomUUID(), hiddenPoster, company, "Hidden job", "HIDDEN");
        UUID reportedListing = UUID.randomUUID();
        jdbc.update(insertListing, reportedListing, reportedPoster, company, "Reported job", "PUBLISHED");
        jdbc.update("INSERT INTO " + schema + ".listing_reports (listing_id, reporter_user_id, detail, status) "
                        + "VALUES (?, ?, 'Synthetic open report', 'OPEN')",
                reportedListing, hiddenPoster);
        String listingRows = "SELECT to_jsonb(listing)::text FROM " + schema + ".listings listing ORDER BY id";
        var originalListings = jdbc.queryForList(listingRows, String.class);

        flyway(schema, MigrationVersion.fromVersion("10")).migrate();

        assertThat(jdbc.queryForList("SELECT id FROM " + schema + ".users WHERE listing_review_required",
                UUID.class)).containsExactly(removedPoster);
        assertThat(jdbc.queryForList("SELECT id FROM " + schema + ".users WHERE NOT listing_review_required",
                UUID.class)).containsExactlyInAnyOrder(hiddenPoster, reportedPoster);
        assertThat(jdbc.queryForList(listingRows, String.class)).containsExactlyElementsOf(originalListings);
        assertThat(jdbc.queryForObject("SELECT status FROM " + schema + ".listing_reports WHERE listing_id = ?",
                String.class, reportedListing)).isEqualTo("OPEN");

        String audit = "INSERT INTO " + schema + ".audit_log (actor_id, action, target_type, target_id, occurred_at)"
                + " VALUES (?, ?, 'LISTING', ?, CAST(? AS timestamptz))";
        UUID old = UUID.randomUUID();
        jdbc.update(insertListing, old, reportedPoster, company, "Old approval", "CLOSED");
        jdbc.update(audit, hiddenPoster, "LISTING_APPROVED", old, "2026-11-01T00:00:00Z");
        jdbc.update(audit, hiddenPoster, "LISTING_REMOVED", removed, "2026-11-02T00:00:00Z");
        jdbc.update(audit, hiddenPoster, "LISTING_APPROVED", reportedListing, "2026-11-03T00:00:00Z");
        jdbc.update(audit, hiddenPoster, "LISTING_APPROVED", reportedListing, "2026-11-04T00:00:00Z");
        UUID undocumented = UUID.randomUUID();
        jdbc.update("INSERT INTO " + schema + ".organizations (id, name, org_type, approval_status) "
                + "VALUES (?, 'Undated removal', 'EXTERNAL_COMPANY', 'APPROVED')", undocumented);
        jdbc.update(insertListing, UUID.randomUUID(), removedPoster, undocumented, "Legacy removal", "REMOVED");
        UUID ambiguous = UUID.randomUUID();
        jdbc.update(insertListing, ambiguous, reportedPoster, undocumented, "Approval", "PUBLISHED");
        jdbc.update(audit, hiddenPoster, "LISTING_APPROVED", ambiguous, "2026-11-04T00:00:00Z");
        flyway(schema, null).migrate();
        assertThat(jdbc.queryForList("SELECT listing_id FROM " + schema + ".company_listing_credits",
                UUID.class)).containsExactly(reportedListing);
    }

    @Test
    void upgradeFromMainV8PreservesPriorBootstrapRevocationAndAudit() {
        String schema = "upgrade_" + UUID.randomUUID().toString().replace("-", "");
        flyway(schema, MigrationVersion.fromVersion("8")).migrate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID user = UUID.randomUUID();
        jdbc.update("INSERT INTO " + schema + ".users (id,email,password_hash,account_type,email_verified)"
                + " VALUES (?, 'former@upr.edu', 'synthetic', 'UPRM_MEMBER', true)", user);
        jdbc.update("INSERT INTO " + schema + ".audit_log (actor_id,action,target_type,target_id)"
                + " VALUES (?, 'ROLE_ASSIGNED', 'USER', ?)", user, user);
        // V19 must skip unverified UPRM accounts and company accounts.
        jdbc.update("INSERT INTO " + schema + ".users (id,email,password_hash,account_type,email_verified)"
                + " VALUES (?, 'unverified@upr.edu', 'synthetic', 'UPRM_MEMBER', false)", UUID.randomUUID());
        jdbc.update("INSERT INTO " + schema + ".users (id,email,password_hash,account_type,email_verified)"
                + " VALUES (?, 'rep@example.test', 'synthetic', 'EXTERNAL_ORGANIZATION', true)", UUID.randomUUID());
        flyway(schema, null).migrate();
        flyway(schema, null).validate();
        assertThat(jdbc.queryForObject("SELECT bootstrap_completed_at IS NOT NULL FROM "
                + schema + ".role_admin_state WHERE id=1", Boolean.class)).isTrue();
        // No moderator role comes back. The only role is the Student role V19 gives the verified UPRM member.
        assertThat(jdbc.queryForList("SELECT u.email || ':' || r.role FROM " + schema + ".role_assignments r JOIN "
                + schema + ".users u ON u.id = r.user_id", String.class)).containsExactly("former@upr.edu:STUDENT");
        assertThat(jdbc.queryForObject("SELECT actor_kind FROM " + schema + ".audit_log WHERE actor_id=?",
                String.class, user)).isEqualTo("USER");
    }

    private Flyway flyway(String schema, MigrationVersion target) {
        var configuration = Flyway.configure()
                .dataSource(dataSource)
                .schemas(schema)
                .defaultSchema(schema);
        if (target != null) {
            configuration.target(target);
        }
        return configuration.load();
    }
}
