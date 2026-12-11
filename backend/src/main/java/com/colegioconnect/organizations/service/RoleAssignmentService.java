package com.colegioconnect.organizations.service;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.colegioconnect.roles.RoleAdminStateRepository;
import com.colegioconnect.accounts.entity.UserStatus;
import com.colegioconnect.organizations.entity.ApprovalStatus;
import com.colegioconnect.accounts.entity.AccountType;
import com.colegioconnect.accounts.entity.User;
import com.colegioconnect.accounts.repository.UserRepository;
import com.colegioconnect.audit.AuditAction;
import com.colegioconnect.audit.AuditService;
import com.colegioconnect.audit.AuditTargetType;
import com.colegioconnect.organizations.dto.RoleAssignmentRequest;
import com.colegioconnect.organizations.dto.RoleAssignmentResponse;
import com.colegioconnect.organizations.entity.OrgType;
import com.colegioconnect.organizations.entity.Organization;
import com.colegioconnect.organizations.entity.Role;
import com.colegioconnect.organizations.entity.RoleAssignment;
import com.colegioconnect.organizations.repository.OrganizationRepository;
import com.colegioconnect.organizations.repository.RoleAssignmentRepository;

@Service
public class RoleAssignmentService {

    private final RoleAssignmentRepository roles;
    private final UserRepository users;
    private final OrganizationRepository organizations;
    private final AuditService auditService;

    private final RoleAdminStateRepository state;

    public RoleAssignmentService(RoleAssignmentRepository roles, UserRepository users,
                                 OrganizationRepository organizations, AuditService auditService, RoleAdminStateRepository state) {
        this.state = state;
        this.roles = roles;
        this.users = users;
        this.organizations = organizations;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<RoleAssignmentResponse> findForUser(UUID userId) {
        return roles.findByUserId(userId).stream().map(RoleAssignmentResponse::from).toList();
    }

    @Transactional
    public RoleAssignmentResponse assign(UUID actorId, RoleAssignmentRequest request) {
        lockAndAuthorize(actorId);
        User user = users.findById(request.userId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found."));

        // Proposal: only UPRM_MEMBER accounts can hold faculty or moderator roles
        if (user.getStatus() != UserStatus.ACTIVE || !user.isEmailVerified()) {
            throw badRequest("Only active verified accounts can receive a role.");
        }
        if (request.role() != Role.COMPANY && user.getAccountType() != AccountType.UPRM_MEMBER) {
            throw badRequest("Only verified UPRM members can receive this role.");
        }

        Organization organization = switch (request.role()) {
            case MODERATOR -> {
                if (request.organizationId() != null) {
                    throw badRequest("The moderator role does not use an organization.");
                }
                yield null;
            }
            case INSTITUTIONAL -> uprmOrganization(request.organizationId());
            case COMPANY -> approvedCompany(user, request.organizationId());
            default -> throw badRequest("Student roles are managed at registration.");
        };

        if (alreadyHasRole(user.getId(), request.role(), organization)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The user already has this role.");
        }

        RoleAssignment saved = roles.save(new RoleAssignment(user, request.role(), organization));
        // Same transaction: if the audit write fails, the role is not saved either
        auditService.record(actorId, AuditAction.ROLE_ASSIGNED, AuditTargetType.USER, user.getId());
        return RoleAssignmentResponse.from(saved);
    }

    @Transactional
    public void revoke(UUID actorId, UUID assignmentId) {
        lockAndAuthorize(actorId);
        RoleAssignment assignment = roles.findById(assignmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Role assignment not found."));

        if (assignment.getRole() == Role.STUDENT) {
            throw badRequest("Student roles are managed at registration.");
        }

        UUID userId = assignment.getUser().getId();
        // Prevents a moderator from locking themselves (and maybe everyone) out by mistake
        if (assignment.getRole() == Role.MODERATOR && userId.equals(actorId)) {
            throw badRequest("You cannot remove your own moderator role.");
        }

        if (assignment.getRole() == Role.MODERATOR
                && roles.hasVerifiedUprmPlatformRole(userId, Role.MODERATOR)
                && roles.countEligibleGlobalModerators(Role.MODERATOR, UserStatus.ACTIVE, AccountType.UPRM_MEMBER) <= 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot remove the last active moderator.");
        }
        roles.delete(assignment);
        auditService.record(actorId, AuditAction.ROLE_REVOKED, AuditTargetType.USER, userId);
    }

    private void lockAndAuthorize(UUID actorId) {
        state.lock();
        if (!roles.hasVerifiedUprmPlatformRole(actorId, Role.MODERATOR)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Moderator authority is no longer current.");
        }
    }

    private Organization approvedCompany(User user, UUID organizationId) {
        if (user.getAccountType() != AccountType.EXTERNAL_ORGANIZATION || organizationId == null) {
            throw badRequest("Company membership requires an external account and organization.");
        }
        Organization company = organizations.findByIdForUpdate(organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found."));
        if (company.getOrgType() != OrgType.EXTERNAL_COMPANY) {
            throw badRequest("Company membership requires an external company.");
        }
        if (company.getApprovalStatus() != ApprovalStatus.APPROVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The company must be approved.");
        }
        return company;
    }

    private Organization uprmOrganization(UUID organizationId) {
        if (organizationId == null) {
            throw badRequest("The institutional role needs an organization.");
        }
        Organization organization = organizations.findById(organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found."));
        if (organization.getOrgType() == OrgType.EXTERNAL_COMPANY) {
            throw badRequest("The institutional role needs a UPRM office or department.");
        }
        return organization;
    }

    private boolean alreadyHasRole(UUID userId, Role role, Organization organization) {
        return organization == null
                ? roles.existsByUserIdAndRoleAndOrganizationIsNull(userId, role)
                : roles.existsByUserIdAndRoleAndOrganizationId(userId, role, organization.getId());
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}