package com.colegioconnect.organizations.service;

import com.colegioconnect.notifications.CompanyDecisionNotice;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.ApplicationEventPublisher;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.colegioconnect.audit.AuditAction;
import com.colegioconnect.audit.AuditService;
import com.colegioconnect.audit.AuditTargetType;
import com.colegioconnect.organizations.dto.CompanyDecisionRequest;
import com.colegioconnect.organizations.entity.ApprovalStatus;
import com.colegioconnect.organizations.entity.OrgType;
import com.colegioconnect.organizations.entity.Organization;
import com.colegioconnect.organizations.repository.OrganizationRepository;

@Service
public class CompanyDecisionService {
    private final OrganizationRepository organizations;
    private final AuditService auditService;

    private final JdbcTemplate jdbc;
    private final ApplicationEventPublisher events;

    public CompanyDecisionService(OrganizationRepository organizations, AuditService auditService,
            JdbcTemplate jdbc, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.events = events;
        this.organizations = organizations;
        this.auditService = auditService;
    }

    @Transactional
    public void decide(UUID actorId, UUID organizationId, CompanyDecisionRequest request) {
        if (request == null || request.decision() == null || request.decision() == ApprovalStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose approval or rejection.");
        }
        String reason = request.reason() == null ? null : request.reason().strip();
        if (reason != null && reason.length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Decision reason is too long.");
        }
        if (request.decision() == ApprovalStatus.REJECTED && (reason == null || reason.isEmpty())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A rejection reason is required.");
        }
        if (reason != null && reason.isEmpty()) {
            reason = null;
        }

        Organization organization = organizations.findByIdForUpdate(organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found."));
        if (organization.getOrgType() != OrgType.EXTERNAL_COMPANY) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only external companies can be decided.");
        }
        if (organization.getApprovalStatus() != ApprovalStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The organization has already been decided.");
        }

        organization.setApprovalStatus(request.decision());
        organization.setDecisionReason(reason);
        if (request.decision() == ApprovalStatus.APPROVED) {
            jdbc.update("""
                    INSERT INTO role_assignments(user_id, role, organization_id)
                    SELECT u.id, 'COMPANY', o.organization_id FROM company_application_owners o
                    JOIN users u ON u.id = o.user_id WHERE o.organization_id = ?
                    AND u.email_verified AND u.account_type = 'EXTERNAL_ORGANIZATION'
                    ON CONFLICT DO NOTHING
                    """, organizationId);
        }
        for (String email : jdbc.queryForList("""
                SELECT u.email FROM company_application_owners o JOIN users u ON u.id = o.user_id
                WHERE o.organization_id = ? AND u.email_verified
                """, String.class, organizationId)) {
            events.publishEvent(new CompanyDecisionNotice(
                    email, organization.getName(), request.decision().name(), reason));
        }
        auditService.record(actorId,
                request.decision() == ApprovalStatus.APPROVED
                        ? AuditAction.ORGANIZATION_APPROVED : AuditAction.ORGANIZATION_REJECTED,
                AuditTargetType.ORGANIZATION, organizationId);
    }
}
