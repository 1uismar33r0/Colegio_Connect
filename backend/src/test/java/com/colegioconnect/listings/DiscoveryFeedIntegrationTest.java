package com.colegioconnect.listings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TimeZone;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.colegioconnect.TestcontainersConfiguration;
import com.colegioconnect.accounts.entity.AccountType;
import com.colegioconnect.accounts.entity.User;
import com.colegioconnect.accounts.entity.UserStatus;
import com.colegioconnect.organizations.entity.ApprovalStatus;
import com.colegioconnect.organizations.entity.OrgType;
import com.colegioconnect.organizations.entity.Organization;
import com.colegioconnect.organizations.entity.Role;
import com.colegioconnect.security.NegativeAuthorizationTestHarness;

/**
 * Discovery feed and listing detail (#21). The frozen I2 catalog is {@link #searchCases()}; it is
 * mirrored, with the fixture, in docs/testing/discovery-search-cases.md.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, DiscoveryFeedIntegrationTest.FixedTime.class})
class DiscoveryFeedIntegrationTest extends NegativeAuthorizationTestHarness {
    private static final Instant NOW = Instant.parse("2026-11-09T00:00:00Z");
    private static final Instant POSTED = Instant.parse("2026-11-08T00:00:00Z");
    private static final ObjectMapper JSON = new ObjectMapper();
    @Autowired private JdbcTemplate jdbc;
    @TestConfiguration static class FixedTime {
        @Bean @Primary Clock fixedDiscoveryClock() { return Clock.fixed(NOW, ZoneOffset.UTC); }
    }
    @AfterEach void clearListings() {
        jdbc.update("DELETE FROM listings");
        jdbc.update("DELETE FROM capstone_teams");
    }

    /** Matrix listing n (1..7) is eligible; distractor n (101..109) is not, by one rule each. */
    private static UUID listing(int n) { return new UUID(0, n); }

    /**
     * One frozen I2 case: a feed query and the exact, ordered matrix listings it must return.
     * {alpha} and {beta} stand for the two office organization IDs created by the fixture.
     */
    record SearchCase(String id, String query, int... expected) {
        @Override public String toString() { return id + " " + query; }
    }

    static Stream<SearchCase> searchCases() {
        return Stream.of(
            new SearchCase("TC-21-AC1-01", "category=JOB", 7, 1),
            new SearchCase("TC-21-AC1-02", "category=INTERNSHIP", 2),
            new SearchCase("TC-21-AC1-03", "category=COOP", 3),
            new SearchCase("TC-21-AC1-04", "category=RESEARCH_POSITION", 4),
            new SearchCase("TC-21-AC1-05", "category=RESEARCH_PARTICIPATION", 5),
            new SearchCase("TC-21-AC1-06", "category=CAPSTONE", 6),
            new SearchCase("TC-21-AC1-07", "sourceLabel=VERIFIED_UPRM_INSTITUTION", 3, 2, 1),
            new SearchCase("TC-21-AC1-08", "sourceLabel=APPROVED_EXTERNAL_COMPANY", 7, 5, 4),
            new SearchCase("TC-21-AC1-09", "sourceLabel=VERIFIED_STUDENT_PROJECT", 6),
            new SearchCase("TC-21-AC1-10", "organizationId={alpha}", 2, 1),
            new SearchCase("TC-21-AC1-11", "organizationId={beta}", 3),
            new SearchCase("TC-21-AC1-12", "deadlineOnOrBefore=2026-11-10", 6, 5, 4, 1),
            new SearchCase("TC-21-AC1-13", "deadlineOnOrBefore=2026-11-11", 7, 6, 5, 4, 3, 2, 1),
            new SearchCase("TC-21-AC1-14", "keyword=quantum", 4, 1),
            new SearchCase("TC-21-AC1-15", "keyword=marine", 5, 3),
            new SearchCase("TC-21-AC1-16", "category=JOB&sourceLabel=APPROVED_EXTERNAL_COMPANY", 7),
            new SearchCase("TC-21-AC1-17", "organizationId={alpha}&deadlineOnOrBefore=2026-11-10", 1),
            new SearchCase("TC-21-AC1-18",
                    "keyword=marine&category=RESEARCH_PARTICIPATION&sourceLabel=APPROVED_EXTERNAL_COMPANY", 5));
    }

    @Test void catalogHasEighteenUniqueCases() {
        List<SearchCase> cases = searchCases().toList();
        assertThat(cases).hasSize(18);
        assertThat(cases.stream().map(SearchCase::id).distinct()).hasSize(18);
        assertThat(cases.stream().map(SearchCase::query).distinct()).hasSize(18);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("searchCases")
    void searchCaseReturnsOnlyMatchingRecordsInStableOrder(SearchCase test) throws Exception {
        Fixture fixture = matrixFixture();
        String query = fixture.resolve(test.query());
        List<String> expected = Arrays.stream(test.expected())
                .mapToObj(n -> listing(n).toString()).toList();

        assertThat(feedIds(fixture.session(), query)).as(test.id()).containsExactlyElementsOf(expected);

        // Page by page, the same query reproduces the same sequence with no repeats or gaps.
        List<String> paged = new ArrayList<>();
        for (int page = 0; page <= expected.size(); page++) {
            paged.addAll(feedIds(fixture.session(), query + "&size=1&page=" + page));
        }
        assertThat(paged).as(test.id() + " paged").containsExactlyElementsOf(expected);
    }

    @Test void matrixDistractorsNeverReachTheFeed() throws Exception {
        Fixture fixture = matrixFixture();
        assertThat(feedIds(fixture.session(), "size=100")).containsExactlyElementsOf(
                Stream.of(7, 6, 5, 4, 3, 2, 1).map(n -> listing(n).toString()).toList());
    }

    @Test void puertoRicoDeadlineBoundaryIgnoresServerTimeZone() throws Exception {
        Fixture fixture = matrixFixture();
        for (String zone : List.of("UTC", "Pacific/Honolulu")) {
            TimeZone previous = TimeZone.getDefault();
            try {
                TimeZone.setDefault(TimeZone.getTimeZone(zone));
                assertThat(feedIds(fixture.session(), "deadlineOnOrBefore=2026-11-10")).as(zone)
                        .contains(listing(1).toString()).doesNotContain(listing(2).toString());
            } finally { TimeZone.setDefault(previous); }
        }
    }

    @Test void feedRowsCarrySourceLabelAndDeadline() throws Exception {
        Fixture fixture = matrixFixture();
        mockMvc.perform(get("/api/listings/feed?sourceLabel=VERIFIED_STUDENT_PROJECT").session(fixture.session()))
                .andExpect(jsonPath("$[0].source").value("Quantum team"))
                .andExpect(jsonPath("$[0].sourceLabel").value("Verified student project"))
                .andExpect(jsonPath("$[0].deadline").value("2026-11-10T18:00:00Z"));
    }

    @Test void detailMatchesTheFeedRowForEverySource() throws Exception {
        Fixture fixture = matrixFixture();
        JsonNode feed = JSON.readTree(mockMvc.perform(get("/api/listings/feed?size=100").session(fixture.session()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(feed).hasSize(7);
        for (JsonNode row : feed) {
            String body = mockMvc.perform(get("/api/listings/" + row.path("id").asString() + "/details")
                            .session(fixture.session()))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            JsonNode detail = JSON.readTree(body);
            for (String field : List.of("id", "title", "source", "sourceLabel", "postedAt", "deadline",
                    "type", "summary", "tags")) {
                assertThat(detail.path(field)).as(row.path("title").asString() + " " + field)
                        .isEqualTo(row.path(field));
            }
            assertPublicOnly(body);
        }
    }

    @Test void detailExposesCategoryAndPublicOwner() throws Exception {
        Fixture fixture = matrixFixture();
        jdbc.update("UPDATE listings SET category_detail = 'Synthetic lab focus' WHERE id = ?", listing(4));
        mockMvc.perform(get("/api/listings/" + listing(4) + "/details").session(fixture.session()))
                .andExpect(jsonPath("$.categoryDetail").value("Synthetic lab focus"));
        mockMvc.perform(get("/api/listings/" + listing(7) + "/details").session(fixture.session()))
                .andExpect(jsonPath("$.categoryDetail").isEmpty());
        mockMvc.perform(get("/api/listings/" + listing(4) + "/details").session(fixture.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Quantum research"))
                .andExpect(jsonPath("$.source").value("Gamma company"))
                .andExpect(jsonPath("$.sourceLabel").value("Approved external company"))
                .andExpect(jsonPath("$.type").value("Research position"))
                .andExpect(jsonPath("$.category").value("RESEARCH_POSITION"))
                .andExpect(jsonPath("$.deadline").value("2026-11-10T12:00:00Z"))
                .andExpect(jsonPath("$.postedAt").value("2026-11-08T00:00:00Z"))
                .andExpect(jsonPath("$.tags[0]").value("synthetic"))
                .andExpect(jsonPath("$.organizationId").value(fixture.company().toString()));
        mockMvc.perform(get("/api/listings/" + listing(6) + "/details").session(fixture.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("Quantum team"))
                .andExpect(jsonPath("$.category").value("CAPSTONE"))
                .andExpect(jsonPath("$.type").value("Capstone sponsorship"))
                .andExpect(jsonPath("$.organizationId").isEmpty());
    }

    @Test void detailHidesEveryIneligibleListingAsNotFound() throws Exception {
        Fixture fixture = matrixFixture();
        List<UUID> hidden = new ArrayList<>();
        for (int n = 101; n <= 109; n++) hidden.add(listing(n));
        hidden.add(UUID.randomUUID());
        for (UUID id : hidden) {
            String body = mockMvc.perform(get("/api/listings/" + id + "/details").session(fixture.session()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404))
                    .andReturn().getResponse().getContentAsString();
            // A 404 for a real listing must not reveal anything about it.
            assertThat(body).as(id.toString()).doesNotContain("Quantum", "Marine", "Synthetic");
        }
        mockMvc.perform(get("/api/listings/not-a-uuid/details").session(fixture.session()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
    }

    @Test void detailFollowsPublisherEligibility() throws Exception {
        Fixture fixture = matrixFixture();
        String path = "/api/listings/" + listing(7) + "/details";
        mockMvc.perform(get(path).session(fixture.session())).andExpect(status().isOk());
        jdbc.update("UPDATE organizations SET approval_status = 'REJECTED' WHERE id = ?", fixture.company());
        mockMvc.perform(get(path).session(fixture.session())).andExpect(status().isNotFound());
    }

    @Test void emptyAndDenied() throws Exception {
        User reader = activeVerifiedUser("feed.empty@upr.edu", Role.STUDENT);
        var session = login(reader, status().isOk());
        String detail = "/api/listings/" + listing(1) + "/details";
        mockMvc.perform(get("/api/listings/feed").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get(detail).session(session)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/listings/feed")).andExpect(status().isUnauthorized());
        mockMvc.perform(get(detail)).andExpect(status().isUnauthorized());
        reader.setStatus(UserStatus.SUSPENDED);
        userRepository.saveAndFlush(reader);
        mockMvc.perform(get("/api/listings/feed").session(session)).andExpect(status().isForbidden());
        mockMvc.perform(get(detail).session(session)).andExpect(status().isForbidden());
    }

    @Test void aliasPrivacyEligibilityAndConstraints() throws Exception {
        User reader=activeVerifiedUser("feed.rules.reader@upr.edu",Role.STUDENT);
        Organization office=organization("Rules office",OrgType.UPRM_OFFICE,ApprovalStatus.APPROVED);
        User publisher=activeVerifiedUser("feed.rules.publisher@upr.edu"); assign(publisher,Role.INSTITUTIONAL,office);
        UUID visible=UUID.randomUUID();
        add(visible,publisher,office.getId(),null,"Visible job","JOB","VERIFIED_UPRM_INSTITUTION","PUBLISHED","2026-11-10T00:00:00Z");
        add(UUID.randomUUID(),publisher,office.getId(),null,"Hidden job","JOB","VERIFIED_UPRM_INSTITUTION","HIDDEN","2026-11-10T00:00:00Z");
        add(UUID.randomUUID(),publisher,office.getId(),null,"Rejected job","JOB","VERIFIED_UPRM_INSTITUTION","REJECTED","2026-11-10T00:00:00Z");
        add(UUID.randomUUID(),publisher,office.getId(),null,"Expired job","JOB","VERIFIED_UPRM_INSTITUTION","PUBLISHED","2026-11-09T00:00:00Z");
        Organization pending=organization("Pending company",OrgType.EXTERNAL_COMPANY,ApprovalStatus.PENDING);
        User external=external("feed.pending@example.com"); assign(external,Role.COMPANY,pending);
        add(UUID.randomUUID(),external,pending.getId(),null,"Pending job","JOB","APPROVED_EXTERNAL_COMPANY","PUBLISHED","2026-11-10T00:00:00Z");
        var session=login(reader,status().isOk());
        String body=mockMvc.perform(get("/api/listings/feed?type=JOB&category=Job").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(visible.toString()))
                .andReturn().getResponse().getContentAsString();
        assertPublicOnly(body);
        mockMvc.perform(get("/api/listings/feed?type=JOB").session(session))
                .andExpect(jsonPath("$.length()").value(1));
        for(String query:List.of("category=JOB&type=COOP","category=Event","type=Event",
                "field=Computing","deadlineOnOrBefore=2026-02-30","sourceLabel=unknown","size=101"))
            mockMvc.perform(get("/api/listings/feed?"+query).session(session))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        UUID team=UUID.randomUUID();
        jdbc.update("INSERT INTO capstone_teams (id,name,owner_user_id) VALUES (?, 'Rules team', ?)",team,reader.getId());
        assertThatThrownBy(()->add(UUID.randomUUID(),reader,office.getId(),team,"Bad owner","CAPSTONE",
                "VERIFIED_STUDENT_PROJECT","PUBLISHED","2026-11-10T00:00:00Z"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(()->add(UUID.randomUUID(),reader,null,team,"Bad type","JOB",
                "VERIFIED_STUDENT_PROJECT","PUBLISHED","2026-11-10T00:00:00Z"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(()->add(UUID.randomUUID(),publisher,UUID.randomUUID(),null,"Unknown org","JOB",
                "VERIFIED_UPRM_INSTITUTION","PUBLISHED","2026-11-10T00:00:00Z"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        publisher.setStatus(UserStatus.SUSPENDED); userRepository.saveAndFlush(publisher);
        mockMvc.perform(get("/api/listings/feed").session(session))
                .andExpect(jsonPath("$.length()").value(0));
    }

    private record Fixture(MockHttpSession session, UUID alpha, UUID beta, UUID company) {
        String resolve(String query) {
            return query.replace("{alpha}", alpha.toString()).replace("{beta}", beta.toString());
        }
    }

    /**
     * The frozen I2 fixture: seven eligible listings (1..7) across six categories, three trust
     * labels, three organizations and one capstone team, plus nine distractors (101..109) that
     * share title words, categories, organizations and deadlines with them but each fail exactly
     * one discovery rule. Every listing is posted at the same instant, so order is by ID descending.
     */
    private Fixture matrixFixture() throws Exception {
        User reader = activeVerifiedUser("feed.matrix.reader@upr.edu", Role.STUDENT);
        Organization alpha = organization("Alpha office", OrgType.UPRM_OFFICE, ApprovalStatus.APPROVED);
        Organization beta = organization("Beta office", OrgType.UPRM_DEPARTMENT, ApprovalStatus.APPROVED);
        Organization company = organization("Gamma company", OrgType.EXTERNAL_COMPANY, ApprovalStatus.APPROVED);
        Organization pending = organization("Delta company", OrgType.EXTERNAL_COMPANY, ApprovalStatus.PENDING);
        User a = activeVerifiedUser("feed.alpha@upr.edu"); assign(a, Role.INSTITUTIONAL, alpha);
        User b = activeVerifiedUser("feed.beta@upr.edu"); assign(b, Role.INSTITUTIONAL, beta);
        User c = external("feed.gamma@example.com"); assign(c, Role.COMPANY, company);
        User d = external("feed.delta@example.com"); assign(d, Role.COMPANY, pending);
        User suspended = user("feed.suspended@upr.edu", UserStatus.SUSPENDED, true);
        assign(suspended, Role.INSTITUTIONAL, alpha);
        User roleless = activeVerifiedUser("feed.roleless@upr.edu");
        User owner = activeVerifiedUser("feed.team@upr.edu", Role.STUDENT);
        UUID team = UUID.randomUUID();
        jdbc.update("INSERT INTO capstone_teams (id, name, owner_user_id) VALUES (?, 'Quantum team', ?)", team, owner.getId());

        add(listing(1),a,alpha.getId(),null,"Quantum job","JOB","VERIFIED_UPRM_INSTITUTION","PUBLISHED","2026-11-11T03:59:59Z");
        add(listing(2),a,alpha.getId(),null,"Internship","INTERNSHIP","VERIFIED_UPRM_INSTITUTION","PUBLISHED","2026-11-11T04:00:00Z");
        add(listing(3),b,beta.getId(),null,"Marine co-op","COOP","VERIFIED_UPRM_INSTITUTION","PUBLISHED","2026-11-12T00:00:00Z");
        add(listing(4),c,company.getId(),null,"Quantum research","RESEARCH_POSITION","APPROVED_EXTERNAL_COMPANY","PUBLISHED","2026-11-10T12:00:00Z");
        add(listing(5),c,company.getId(),null,"Marine participation","RESEARCH_PARTICIPATION","APPROVED_EXTERNAL_COMPANY","PUBLISHED","2026-11-11T03:00:00Z");
        add(listing(6),owner,null,team,"Team capstone","CAPSTONE","VERIFIED_STUDENT_PROJECT","PUBLISHED","2026-11-10T18:00:00Z");
        add(listing(7),c,company.getId(),null,"Company job","JOB","APPROVED_EXTERNAL_COMPANY","PUBLISHED","2026-11-12T00:00:00Z");

        add(listing(101),a,alpha.getId(),null,"Quantum hidden job","JOB","VERIFIED_UPRM_INSTITUTION","HIDDEN","2026-11-10T00:00:00Z");
        add(listing(102),b,beta.getId(),null,"Marine co-op in review","COOP","VERIFIED_UPRM_INSTITUTION","IN_REVIEW","2026-11-10T00:00:00Z");
        add(listing(103),owner,null,team,"Quantum draft capstone","CAPSTONE","VERIFIED_STUDENT_PROJECT","DRAFT","2026-11-10T00:00:00Z");
        add(listing(104),c,company.getId(),null,"Marine closed research","RESEARCH_POSITION","APPROVED_EXTERNAL_COMPANY","CLOSED","2026-11-10T00:00:00Z");
        add(listing(105),c,company.getId(),null,"Quantum rejected job","JOB","APPROVED_EXTERNAL_COMPANY","REJECTED","2026-11-10T00:00:00Z");
        add(listing(106),a,alpha.getId(),null,"Quantum expired internship","INTERNSHIP","VERIFIED_UPRM_INSTITUTION","PUBLISHED","2026-11-08T12:00:00Z");
        add(listing(107),d,pending.getId(),null,"Marine pending participation","RESEARCH_PARTICIPATION","APPROVED_EXTERNAL_COMPANY","PUBLISHED","2026-11-10T00:00:00Z");
        add(listing(108),suspended,alpha.getId(),null,"Quantum suspended job","JOB","VERIFIED_UPRM_INSTITUTION","PUBLISHED","2026-11-10T00:00:00Z");
        add(listing(109),roleless,beta.getId(),null,"Marine roleless co-op","COOP","VERIFIED_UPRM_INSTITUTION","PUBLISHED","2026-11-10T00:00:00Z");

        return new Fixture(login(reader, status().isOk()), alpha.getId(), beta.getId(), company.getId());
    }

    private List<String> feedIds(MockHttpSession session, String query) throws Exception {
        String body = mockMvc.perform(get("/api/listings/feed?" + query).session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return StreamSupport.stream(JSON.readTree(body).spliterator(), false)
                .map(item -> item.path("id").asString()).toList();
    }

    /** I7: discovery responses carry no account, publisher or contact data. */
    private static void assertPublicOnly(String body) {
        assertThat(body).doesNotContain("passwordHash", "publisherUserId", "publisher_user_id",
                "@upr.edu", "@example.com", "email");
    }

    private User external(String email) {
        User user=new User(email,passwordEncoder.encode(TEST_PASSWORD),AccountType.EXTERNAL_ORGANIZATION);
        user.setEmailVerified(true); return userRepository.save(user);
    }
    private void add(UUID id,User publisher,UUID org,UUID team,String title,String category,
            String label,String state,String closes) {
        jdbc.update("INSERT INTO listings (id,publisher_user_id,organization_id,capstone_team_id,title,summary,"
                + "opportunity_type,tags,trust_label,status,posted_at,closes_at) VALUES (?,?,?,?,?,"
                + "'Synthetic summary',?,'{synthetic}',?,?,?,?)", id,publisher.getId(),org,team,title,category,label,state,
                "DRAFT".equals(state)?null:Timestamp.from(POSTED),Timestamp.from(Instant.parse(closes)));
    }
}
