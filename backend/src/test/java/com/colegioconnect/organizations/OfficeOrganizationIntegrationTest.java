package com.colegioconnect.organizations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.server.ResponseStatusException;

import com.colegioconnect.TestcontainersConfiguration;
import com.colegioconnect.accounts.entity.AccountType;
import com.colegioconnect.accounts.entity.User;
import com.colegioconnect.accounts.entity.UserStatus;
import com.colegioconnect.organizations.entity.ApprovalStatus;
import com.colegioconnect.organizations.entity.OrgType;
import com.colegioconnect.organizations.entity.Organization;
import com.colegioconnect.organizations.dto.OfficeRequest;
import com.colegioconnect.organizations.entity.Role;
import com.colegioconnect.organizations.service.OfficeOrganizationService;
import com.colegioconnect.security.NegativeAuthorizationTestHarness;

import tools.jackson.databind.ObjectMapper;

/** Moderators create UPRM office and department records in the app (US2/US5, O3 audit). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OfficeOrganizationIntegrationTest extends NegativeAuthorizationTestHarness {
    private static final String OFFICES = "/api/admin/organizations/offices";
    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired private JdbcTemplate jdbc;
    @Autowired private OfficeOrganizationService offices;

    @Test
    void moderatorCreatesAnOfficeAndADepartmentThatAreApprovedListedAndAudited() throws Exception {
        User moderator = activeVerifiedUser("offices.moderator@upr.edu", Role.MODERATOR);
        MockHttpSession session = login(moderator, status().isOk());

        UUID office = created(mockMvc.perform(create(session, "  Office of   Student Research ", "UPRM_OFFICE"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Office of Student Research"))
                .andExpect(jsonPath("$.type").value("UPRM_OFFICE"))
                .andExpect(jsonPath("$.members").value(0))
                .andReturn().getResponse().getContentAsString());
        UUID department = created(mockMvc.perform(create(session, "Department of Biology", "UPRM_DEPARTMENT"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());

        Organization stored = organizationRepository.findById(office).orElseThrow();
        assertThat(stored.getApprovalStatus()).isEqualTo(ApprovalStatus.APPROVED);
        assertThat(stored.getOrgType()).isEqualTo(OrgType.UPRM_OFFICE);

        mockMvc.perform(get(OFFICES).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Department of Biology"))
                .andExpect(jsonPath("$[1].id").value(office.toString()));

        List<Map<String, Object>> events = jdbc.queryForList(
                "SELECT actor_id, target_type, target_id FROM audit_log WHERE action = 'ORGANIZATION_CREATED'");
        assertThat(events).hasSize(2).allSatisfy(event -> {
            assertThat(event.get("actor_id")).isEqualTo(moderator.getId());
            assertThat(event.get("target_type")).isEqualTo("ORGANIZATION");
        });
        assertThat(events).extracting(event -> event.get("target_id")).containsExactlyInAnyOrder(office, department);

        // Offices are not companies: they never enter the company approval queue.
        mockMvc.perform(get("/api/admin/organizations/pending").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void aCreatedOfficeCanReceiveMembersWhoThenUseTheOfficeArea() throws Exception {
        User moderator = activeVerifiedUser("offices.assign@upr.edu", Role.MODERATOR);
        User staff = activeVerifiedUser("offices.staff@upr.edu");
        MockHttpSession session = login(moderator, status().isOk());
        UUID office = created(mockMvc.perform(create(session, "Placement Office", "UPRM_OFFICE"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());

        mockMvc.perform(post("/api/admin/role-assignments").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + staff.getId() + "\",\"role\":\"INSTITUTIONAL\","
                                + "\"organizationId\":\"" + office + "\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(get(OFFICES).session(session))
                .andExpect(jsonPath("$[0].members").value(1));

        mockMvc.perform(get("/api/institution/overview").param("organizationId", office.toString())
                        .session(login(staff, status().isOk())))
                .andExpect(status().isOk());
    }

    @Test
    void invalidNamesTypesAndDuplicatesAreRejectedWithoutWritingAnything() throws Exception {
        User moderator = activeVerifiedUser("offices.rules@upr.edu", Role.MODERATOR);
        MockHttpSession session = login(moderator, status().isOk());
        mockMvc.perform(create(session, "Registrar", "UPRM_OFFICE")).andExpect(status().isCreated());

        for (String body : List.of(
                "{\"name\":\"\",\"type\":\"UPRM_OFFICE\"}",
                "{\"name\":\"   \",\"type\":\"UPRM_OFFICE\"}",
                "{\"name\":\"X\",\"type\":\"UPRM_OFFICE\"}",
                "{\"name\":\"" + "a".repeat(256) + "\",\"type\":\"UPRM_OFFICE\"}",
                "{\"name\":\"Some company\",\"type\":\"EXTERNAL_COMPANY\"}",
                "{\"name\":\"Unknown type\",\"type\":\"CLUB\"}",
                "{\"name\":\"No type\"}")) {
            mockMvc.perform(post(OFFICES).session(session).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        // Same name ignoring case and spacing, even as the other type.
        for (String duplicate : List.of("registrar", "  REGISTRAR  ")) {
            mockMvc.perform(create(session, duplicate, "UPRM_DEPARTMENT")).andExpect(status().isConflict());
        }
        assertThat(officeCount()).isEqualTo(1);
        assertThat(auditCount()).isEqualTo(1);
    }

    @Test
    void concurrentCreationOfTheSameNameMakesExactlyOneOffice() throws Exception {
        User moderator = activeVerifiedUser("offices.race@upr.edu", Role.MODERATOR);
        MockHttpSession session = login(moderator, status().isOk());
        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Callable<Integer> attempt = () -> {
                start.await();
                return mockMvc.perform(create(session, "Cooperative Education Office", "UPRM_OFFICE"))
                        .andReturn().getResponse().getStatus();
            };
            results.add(pool.submit(attempt));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> result : results) statuses.add(result.get());
        pool.shutdown();
        assertThat(statuses).containsExactlyInAnyOrder(201, 409, 409, 409);
        assertThat(officeCount()).isEqualTo(1);
    }

    @Test
    void onlyCurrentModeratorsCanListOrCreateOffices() throws Exception {
        User moderator = activeVerifiedUser("offices.denied.mod@upr.edu", Role.MODERATOR);
        User student = activeVerifiedUser("offices.denied.student@upr.edu", Role.STUDENT);
        Organization office = organization("Existing office", OrgType.UPRM_OFFICE, ApprovalStatus.APPROVED);
        User institutional = activeVerifiedUser("offices.denied.staff@upr.edu");
        assign(institutional, Role.INSTITUTIONAL, office);
        Organization company = organization("Synthetic company", OrgType.EXTERNAL_COMPANY, ApprovalStatus.APPROVED);
        User representative = new User("offices.denied@example.com",
                passwordEncoder.encode(TEST_PASSWORD), AccountType.EXTERNAL_ORGANIZATION);
        representative.setEmailVerified(true);
        representative = userRepository.save(representative);
        assign(representative, Role.COMPANY, company);

        mockMvc.perform(get(OFFICES)).andExpect(status().isUnauthorized());
        mockMvc.perform(create(null, "Anonymous office", "UPRM_OFFICE")).andExpect(status().isUnauthorized());
        for (User other : List.of(student, institutional, representative)) {
            MockHttpSession session = login(other, status().isOk());
            mockMvc.perform(get(OFFICES).session(session)).andExpect(status().isForbidden());
            mockMvc.perform(create(session, "Forbidden office", "UPRM_OFFICE")).andExpect(status().isForbidden());
        }

        MockHttpSession session = login(moderator, status().isOk());
        mockMvc.perform(post(OFFICES).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"No token office\",\"type\":\"UPRM_OFFICE\"}"))
                .andExpect(status().isForbidden());

        roleAssignmentRepository.deleteAll(roleAssignmentRepository.findByUserId(moderator.getId()));
        mockMvc.perform(create(session, "Revoked office", "UPRM_OFFICE")).andExpect(status().isForbidden());
        assign(moderator, Role.MODERATOR, null);
        moderator.setStatus(UserStatus.SUSPENDED);
        userRepository.saveAndFlush(moderator);
        mockMvc.perform(create(session, "Suspended office", "UPRM_OFFICE")).andExpect(status().isForbidden());

        assertThat(officeCount()).isEqualTo(1);
        assertThat(auditCount()).isZero();
    }

    @Test
    void theServiceRechecksModerationInsideTheCreationLock() {
        // Covers a role revoked after the request passed @PreAuthorize.
        User former = activeVerifiedUser("offices.former@upr.edu");
        assertThatThrownBy(() -> offices.create(former.getId(),
                        new OfficeRequest("Race office", OrgType.UPRM_OFFICE)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(403));
        assertThat(officeCount()).isZero();
        assertThat(auditCount()).isZero();
    }

    private static MockHttpServletRequestBuilder create(MockHttpSession session, String name, String type) {
        MockHttpServletRequestBuilder request = post(OFFICES).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":" + JSON.writeValueAsString(name) + ",\"type\":\"" + type + "\"}");
        return session == null ? request : request.session(session);
    }

    private static UUID created(String body) {
        return UUID.fromString(JSON.readTree(body).path("id").asString());
    }

    private int officeCount() {
        return jdbc.queryForObject("SELECT count(*) FROM organizations "
                + "WHERE org_type IN ('UPRM_OFFICE', 'UPRM_DEPARTMENT')", Integer.class);
    }

    private int auditCount() {
        return jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE action = 'ORGANIZATION_CREATED'",
                Integer.class);
    }
}
