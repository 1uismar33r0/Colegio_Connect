package com.colegioconnect.organizations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.springframework.web.server.ResponseStatusException;
import com.colegioconnect.organizations.service.RoleAssignmentService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.ResultActions;

import com.colegioconnect.TestcontainersConfiguration;
import com.colegioconnect.accounts.entity.User;
import com.colegioconnect.accounts.entity.UserStatus;
import com.colegioconnect.audit.AuditAction;
import com.colegioconnect.audit.AuditTargetType;
import com.colegioconnect.organizations.entity.ApprovalStatus;
import com.colegioconnect.organizations.entity.OrgType;
import com.colegioconnect.organizations.entity.Organization;
import com.colegioconnect.organizations.entity.Role;
import com.colegioconnect.organizations.entity.RoleAssignment;
import com.colegioconnect.notifications.FakeEmailSender;
import com.colegioconnect.organizations.service.AdminBootstrap;
import com.colegioconnect.security.NegativeAuthorizationTestHarness;

@SpringBootTest(properties = {"app.mail.provider=fake", "app.registration-url=https://campus.example.test/register"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RoleAssignmentIntegrationTest extends NegativeAuthorizationTestHarness {

    @Autowired private AdminBootstrap adminBootstrap;
    @Autowired private RoleAssignmentService roleService;

    @Autowired private FakeEmailSender mail;

    @Test
    void invitationsUseSelfRegistrationWithoutCreatingCredentials() throws Exception {
        mail.clear();
        var mod = login(activeVerifiedUser("moderator@upr.edu", Role.MODERATOR));
        var student = login(activeVerifiedUser("reader@upr.edu", Role.STUDENT));
        String path = "/api/admin/users/invitations";
        String body = "{\"email\":\"Invite@upr.edu\"}";
        mockMvc.perform(post(path).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(path).session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(path).session(mod).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(path).session(mod).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("upr.edu", "example.test"))).andExpect(status().isBadRequest());
        assertThat(mail.getSentMessages()).isEmpty();
        mail.failNext(new RuntimeException("Unavailable"));
        mockMvc.perform(post(path).session(mod).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isServiceUnavailable());
        for (String request : java.util.List.of(body, body.toLowerCase(java.util.Locale.ROOT), body.replace("Invite", "reader"))) {
            var response = mockMvc.perform(post(path).with(csrf()).session(mod)
                            .contentType(MediaType.APPLICATION_JSON).content(request))
                    .andExpect(status().isNoContent()).andReturn().getResponse();
            assertThat(response.getContentAsString()).isEmpty();
        }
        assertThat(mail.getSentMessages()).singleElement().satisfies(message -> {
            assertThat(message.to()).isEqualTo("invite@upr.edu");
            assertThat(message.body()).contains("https://campus.example.test/register").doesNotContain("token=", TEST_PASSWORD);
        });
        assertThat(userRepository.existsByEmail("invite@upr.edu")).isFalse();
    }

    // ---- Assign ----

    @Test
    void moderatorAssignsInstitutionalRoleAndItIsAudited() throws Exception {
        User moderator = activeVerifiedUser("mod@upr.edu", Role.MODERATOR);
        User professor = activeVerifiedUser("prof@upr.edu");
        Organization office = organization("Registrar", OrgType.UPRM_OFFICE, ApprovalStatus.APPROVED);

        assign(login(moderator), professor.getId(), "INSTITUTIONAL", office.getId())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("INSTITUTIONAL"))
                .andExpect(jsonPath("$.organizationId").value(office.getId().toString()));

        assertThat(roleAssignmentRepository.existsByUserIdAndRoleAndOrganizationId(
                professor.getId(), Role.INSTITUTIONAL, office.getId())).isTrue();
        assertThat(auditEventRepository.findAll()).singleElement().satisfies(event -> {
            assertThat(event.getActorId()).isEqualTo(moderator.getId());
            assertThat(event.getAction()).isEqualTo(AuditAction.ROLE_ASSIGNED);
            assertThat(event.getTargetType()).isEqualTo(AuditTargetType.USER);
            assertThat(event.getTargetId()).isEqualTo(professor.getId());
            assertThat(event.getOccurredAt()).isNotNull();
        });
    }

    @Test
    void moderatorCanAssignAnotherModerator() throws Exception {
        User moderator = activeVerifiedUser("mod@upr.edu", Role.MODERATOR);
        User other = activeVerifiedUser("other@upr.edu");

        assign(login(moderator), other.getId(), "MODERATOR", null)
                .andExpect(status().isCreated());

        assertThat(roleAssignmentRepository.existsByUserIdAndRoleAndOrganizationIsNull(
                other.getId(), Role.MODERATOR)).isTrue();
    }

    // ---- Revoke ----

    @Test
    void moderatorRevokesRoleAndItIsAudited() throws Exception {
        User moderator = activeVerifiedUser("mod@upr.edu", Role.MODERATOR);
        User professor = activeVerifiedUser("prof@upr.edu");
        Organization office = organization("Registrar", OrgType.UPRM_OFFICE, ApprovalStatus.APPROVED);
        RoleAssignment assignment = assign(professor, Role.INSTITUTIONAL, office);

        mockMvc.perform(delete("/api/admin/role-assignments/{id}", assignment.getId())
                        .session(login(moderator)).with(csrf()))
                .andExpect(status().isNoContent());

        assertThat(roleAssignmentRepository.findById(assignment.getId())).isEmpty();
        assertThat(auditEventRepository.findAll()).singleElement().satisfies(event -> {
            assertThat(event.getAction()).isEqualTo(AuditAction.ROLE_REVOKED);
            assertThat(event.getActorId()).isEqualTo(moderator.getId());
            assertThat(event.getTargetId()).isEqualTo(professor.getId());
        });
    }

    @Test
    void moderatorCannotRemoveTheirOwnModeratorRole() throws Exception {
        User moderator = activeVerifiedUser("mod@upr.edu");
        RoleAssignment own = assign(moderator, Role.MODERATOR, null);

        mockMvc.perform(delete("/api/admin/role-assignments/{id}", own.getId())
                        .session(login(moderator)).with(csrf()))
                .andExpect(status().isBadRequest());

        assertThat(roleAssignmentRepository.findById(own.getId())).isPresent();
        assertThat(auditEventRepository.count()).isZero();
    }

    @Test
    void moderatorCanListRolesOfAUser() throws Exception {
        User moderator = activeVerifiedUser("mod@upr.edu", Role.MODERATOR);
        User professor = activeVerifiedUser("prof@upr.edu");
        Organization office = organization("Registrar", OrgType.UPRM_OFFICE, ApprovalStatus.APPROVED);
        assign(professor, Role.INSTITUTIONAL, office);

        mockMvc.perform(get("/api/admin/role-assignments").param("userId", professor.getId().toString())
                        .session(login(moderator)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].role").value("INSTITUTIONAL"));
    }

    // ---- Denials (acceptance criterion: non-admins get 403) ----

    @Test
    void nonModeratorGets403AndNothingChanges() throws Exception {
        User student = activeVerifiedUser("student@upr.edu", Role.STUDENT);
        User professor = activeVerifiedUser("prof@upr.edu");
        Organization office = organization("Registrar", OrgType.UPRM_OFFICE, ApprovalStatus.APPROVED);

        assign(login(student), professor.getId(), "INSTITUTIONAL", office.getId())
                .andExpect(status().isForbidden());

        assertThat(roleAssignmentRepository.findByUserId(professor.getId())).isEmpty();
        assertThat(auditEventRepository.count()).isZero();
    }

    @Test
    void anonymousGets401() throws Exception {
        mockMvc.perform(post("/api/admin/role-assignments").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(UUID.randomUUID(), "MODERATOR", null)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void suspendedModeratorGets403WithExistingSession() throws Exception {
        User moderator = activeVerifiedUser("mod@upr.edu", Role.MODERATOR);
        User other = activeVerifiedUser("other@upr.edu");
        MockHttpSession session = login(moderator);

        moderator.setStatus(UserStatus.SUSPENDED);
        userRepository.saveAndFlush(moderator);

        assign(session, other.getId(), "MODERATOR", null).andExpect(status().isForbidden());
        assertThat(auditEventRepository.count()).isZero();
    }

    // ---- Invalid requests ----

    @Test
    void invalidRoleAndOrganizationCombinationsAreRejected() throws Exception {
        User moderator = activeVerifiedUser("mod@upr.edu", Role.MODERATOR);
        User target = activeVerifiedUser("target@upr.edu");
        Organization office = organization("Registrar", OrgType.UPRM_OFFICE, ApprovalStatus.APPROVED);
        Organization company = organization("Acme", OrgType.EXTERNAL_COMPANY, ApprovalStatus.APPROVED);
        MockHttpSession session = login(moderator);

        // institutional needs a UPRM organization
        assign(session, target.getId(), "INSTITUTIONAL", null).andExpect(status().isBadRequest());
        assign(session, target.getId(), "INSTITUTIONAL", company.getId()).andExpect(status().isBadRequest());
        var pending = organization("Pending office", OrgType.UPRM_OFFICE, ApprovalStatus.PENDING);
        assign(session, target.getId(), "INSTITUTIONAL", pending.getId()).andExpect(status().isBadRequest());
        // moderator is a platform role, no organization
        assign(session, target.getId(), "MODERATOR", office.getId()).andExpect(status().isBadRequest());
        // Student is global too
        assign(session, target.getId(), "STUDENT", office.getId()).andExpect(status().isBadRequest());

        assertThat(roleAssignmentRepository.findByUserId(target.getId())).isEmpty();
        assertThat(auditEventRepository.count()).isZero();
    }

    @Test
    void unverifiedUserCannotReceiveARole() throws Exception {
        User moderator = activeVerifiedUser("mod@upr.edu", Role.MODERATOR);
        User unverified = user("new@upr.edu", UserStatus.ACTIVE, false);

        assign(login(moderator), unverified.getId(), "MODERATOR", null)
                .andExpect(status().isBadRequest());
    }

    @Test
    void assigningTheSameRoleTwiceReturns409() throws Exception {
        User moderator = activeVerifiedUser("mod@upr.edu", Role.MODERATOR);
        User other = activeVerifiedUser("other@upr.edu", Role.MODERATOR);

        assign(login(moderator), other.getId(), "MODERATOR", null)
                .andExpect(status().isConflict());
        assertThat(auditEventRepository.count()).isZero();
    }

    // ---- First admin bootstrap ----

    @Test
    void bootstrapDoesNothingWhenNotConfigured() {
        activeVerifiedUser("first@upr.edu");

        adminBootstrap.run(null); // tests run without APP_BOOTSTRAP_ADMIN_EMAIL

        assertThat(roleAssignmentRepository.existsByRole(Role.MODERATOR)).isFalse();
    }

    @Test
    void companyAccessCannotBeChangedThroughGenericRoles() throws Exception {
        User mod = activeVerifiedUser("scope.mod@upr.edu", Role.MODERATOR);
        User companyUser = new User("scope@example.test", passwordEncoder.encode(TEST_PASSWORD),
                com.colegioconnect.accounts.entity.AccountType.EXTERNAL_ORGANIZATION);
        companyUser.setEmailVerified(true);
        userRepository.saveAndFlush(companyUser);
        Organization first = organization("First", OrgType.EXTERNAL_COMPANY, ApprovalStatus.APPROVED);
        MockHttpSession session = login(mod);
        assign(session, companyUser.getId(), "COMPANY", first.getId()).andExpect(status().isBadRequest());
        assign(session, companyUser.getId(), "STUDENT", null).andExpect(status().isBadRequest());
        UUID id = assign(companyUser, Role.COMPANY, first).getId();
        mockMvc.perform(delete("/api/admin/role-assignments/{id}", id).session(session).with(csrf()))
                .andExpect(status().isBadRequest());
        assertThat(roleAssignmentRepository.findById(id)).isPresent();
        assertThat(auditEventRepository.count()).isZero();
    }

    @Test
    void studentRevocationSurvivesLoginAndAppliesToExistingSessions() throws Exception {
        var mod = activeVerifiedUser("mod@upr.edu", Role.MODERATOR);
        var student = activeVerifiedUser("learner@upr.edu", Role.STUDENT);
        var admin = login(mod);
        var original = login(student);
        var id = roleAssignmentRepository.findByUserId(student.getId()).getFirst().getId();
        mockMvc.perform(get("/api/me/activity").session(original)).andExpect(status().isOk());
        mockMvc.perform(delete("/api/admin/role-assignments/{id}", id).session(admin).with(csrf()))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/auth/verify").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"learner@upr.edu\",\"code\":\"000000\"}"))
                .andExpect(status().isBadRequest());
        for (var session : java.util.List.of(original, login(student))) {
            mockMvc.perform(get("/api/me/activity").session(session)).andExpect(status().isForbidden());
            mockMvc.perform(get("/api/student/applications").session(session)).andExpect(status().isForbidden());
            mockMvc.perform(get("/api/auth/me").session(session)).andExpect(jsonPath("$.roles").isEmpty());
        }
        assign(admin, student.getId(), "STUDENT", null).andExpect(status().isCreated());
        assign(admin, student.getId(), "STUDENT", null).andExpect(status().isConflict());
        mockMvc.perform(get("/api/me/activity").session(original)).andExpect(status().isOk());
        assertThat(auditEventRepository.findAll()).extracting(e -> e.getAction())
                .containsExactlyInAnyOrder(AuditAction.ROLE_ASSIGNED, AuditAction.ROLE_REVOKED);
    }

    @Test
    void directoryIsBoundedLiteralAndModeratorOnly() throws Exception {
        var mod = login(activeVerifiedUser("admin@upr.edu", Role.MODERATOR));
        var student = login(activeVerifiedUser("student@upr.edu", Role.STUDENT));
        String path = "/api/admin/users";
        var target = userRepository.findByEmail("student@upr.edu").orElseThrow();
        organization("Office", OrgType.UPRM_OFFICE, ApprovalStatus.APPROVED);
        organization("Company", OrgType.EXTERNAL_COMPANY, ApprovalStatus.APPROVED);
        for (String url : java.util.List.of(path + "/offices", path + "/" + target.getId())) {
            mockMvc.perform(get(url).session(student)).andExpect(status().isForbidden());
        }
        mockMvc.perform(get(path + "/offices").session(mod)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].name").value("Office"));
        mockMvc.perform(get(path + "/" + target.getId()).session(mod)).andExpect(status().isOk())
                .andExpect(jsonPath("$.emailVerified").value(true)).andExpect(jsonPath("$.passwordHash").doesNotExist());
        mockMvc.perform(get(path + "/" + UUID.randomUUID()).session(mod)).andExpect(status().isNotFound());
        mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(path).session(student)).andExpect(status().isForbidden());
        mockMvc.perform(get(path).session(mod).param("size","1").param("page","1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items[0].email").value("student@upr.edu"));
        mockMvc.perform(get(path).session(mod).param("email","STUD"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(get(path).session(mod).param("email","%_"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get(path).session(mod).param("page","10001")).andExpect(status().isBadRequest());
    }

    @Test
    void revokedModeratorSessionCannotRemoveTheRemainingModerator() throws Exception {
        User actor = activeVerifiedUser("former@upr.edu", Role.MODERATOR);
        User remaining = activeVerifiedUser("remaining@upr.edu", Role.MODERATOR);
        MockHttpSession session = login(actor);
        roleAssignmentRepository.deleteAll(roleAssignmentRepository.findByUserId(actor.getId()));
        UUID id = roleAssignmentRepository.findByUserId(remaining.getId()).getFirst().getId();
        mockMvc.perform(delete("/api/admin/role-assignments/{id}", id).session(session).with(csrf()))
                .andExpect(status().isForbidden());
        assertThat(roleAssignmentRepository.existsById(id)).isTrue();
        mockMvc.perform(get("/api/admin/users").param("email", remaining.getEmail()).session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void moderatorSearchesExactEmailWithMinimalPagedResponse() throws Exception {
        User moderator = activeVerifiedUser("search.moderator@upr.edu", Role.MODERATOR);
        User target = activeVerifiedUser("search.target@upr.edu", Role.STUDENT);
        Organization office = organization("Search office", OrgType.UPRM_OFFICE, ApprovalStatus.APPROVED);
        assign(target, Role.INSTITUTIONAL, office);
        MockHttpSession session = login(moderator, status().isOk());

        String body = mockMvc.perform(get("/api/admin/users?email=SEARCH.TARGET@UPR.EDU&page=0&size=1")
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(target.getId().toString()))
                .andExpect(jsonPath("$.items[0].email").value(target.getEmail()))
                .andExpect(jsonPath("$.items[0].accountType").value("UPRM_MEMBER"))
                .andExpect(jsonPath("$.items[0].emailVerified").value(true))
                .andExpect(jsonPath("$.items[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.items[0].roles[0]").value("INSTITUTIONAL"))
                .andExpect(jsonPath("$.items[0].roles[1]").value("STUDENT"))
                .andExpect(jsonPath("$.items[0].roleAssignments.length()").value(2))
                .andExpect(jsonPath("$.items[0].roleAssignments[0].organizationId")
                        .value(office.getId().toString()))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("passwordHash", "verificationCode", "session", "token", "password");

        mockMvc.perform(get("/api/admin/users?email=search.target@upr.edu&page=1&size=1")
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(get("/api/admin/users?email=x&size=101").session(session))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/users").param("email", "a".repeat(255)).session(session))
                .andExpect(status().isBadRequest());
    }

    @Test
    void competingRevocationsKeepOneEligibleModerator() throws Exception {
        User first = activeVerifiedUser("first.concurrent@upr.edu", Role.MODERATOR);
        User second = activeVerifiedUser("second.concurrent@upr.edu", Role.MODERATOR);
        UUID firstGrant = roleAssignmentRepository.findByUserId(first.getId()).getFirst().getId();
        UUID secondGrant = roleAssignmentRepository.findByUserId(second.getId()).getFirst().getId();
        CountDownLatch start = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var a = workers.submit(() -> revokeAfter(start, first.getId(), secondGrant));
            var b = workers.submit(() -> revokeAfter(start, second.getId(), firstGrant));
            start.countDown();
            assertThat(List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(204, 403);
        }
        assertThat(roleAssignmentRepository.count()).isEqualTo(1);
        assertThat(auditEventRepository.count()).isEqualTo(1);
    }

    private int revokeAfter(CountDownLatch start, UUID actor, UUID assignment) throws Exception {
        if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Timed out waiting for start");
        try {
            roleService.revoke(actor, assignment);
            return 204;
        } catch (ResponseStatusException e) {
            return e.getStatusCode().value();
        }
    }

    // ---- Helpers ----

    private MockHttpSession login(User user) throws Exception {
        return login(user, status().isOk());
    }

    private ResultActions assign(MockHttpSession session, UUID userId, String role, UUID organizationId)
            throws Exception {
        return mockMvc.perform(post("/api/admin/role-assignments")
                .session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(userId, role, organizationId)));
    }

    private static String json(UUID userId, String role, UUID organizationId) {
        String org = organizationId == null ? "null" : "\"" + organizationId + "\"";
        return "{\"userId\":\"" + userId + "\",\"role\":\"" + role + "\",\"organizationId\":" + org + "}";
    }
}