package com.colegioconnect.organizations.service;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.colegioconnect.audit.AuditAction;
import com.colegioconnect.audit.AuditService;
import com.colegioconnect.audit.AuditTargetType;
import com.colegioconnect.organizations.dto.OfficeRequest;
import com.colegioconnect.organizations.dto.OfficeResponse;
import com.colegioconnect.organizations.entity.ApprovalStatus;
import com.colegioconnect.organizations.entity.OrgType;
import com.colegioconnect.organizations.entity.Organization;
import com.colegioconnect.organizations.repository.OrganizationRepository;
import com.colegioconnect.security.AuthorizationPolicy;

/**
 * UPRM office and department records, created by moderators (proposal access model: offices and
 * departments are organization records linked to their authorized members). They are approved on
 * creation; members get access only when a moderator assigns them the institutional role.
 */
@Service
public class OfficeOrganizationService {

    private final OrganizationRepository organizations;
    private final AuditService audit;
    private final AuthorizationPolicy authz;
    private final JdbcTemplate jdbc;

    public OfficeOrganizationService(OrganizationRepository organizations, AuditService audit,
                                     AuthorizationPolicy authz, JdbcTemplate jdbc) {
        this.organizations = organizations;
        this.audit = audit;
        this.authz = authz;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<OfficeResponse> list() {
        return jdbc.query("""
                SELECT o.id, o.name, o.org_type,
                       (SELECT count(*) FROM role_assignments ra
                         WHERE ra.organization_id = o.id AND ra.role = 'INSTITUTIONAL') AS members
                  FROM organizations o
                 WHERE o.org_type IN ('UPRM_OFFICE', 'UPRM_DEPARTMENT') AND o.approval_status = 'APPROVED'
                 ORDER BY lower(o.name), o.id
                """, (rs, row) -> new OfficeResponse(rs.getObject("id", UUID.class), rs.getString("name"),
                OrgType.valueOf(rs.getString("org_type")), rs.getLong("members")));
    }

    @Transactional
    public OfficeResponse create(UUID actorId, OfficeRequest request) {
        String name = request.name() == null ? "" : request.name().strip().replaceAll("\\s+", " ");
        if (name.length() < 2 || name.length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Enter an office or department name between 2 and 255 characters.");
        }
        OrgType type = request.type();
        if (type != OrgType.UPRM_OFFICE && type != OrgType.UPRM_DEPARTMENT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Choose a UPRM office or department. Companies register and are approved instead.");
        }
        // One creation at a time, so two moderators cannot create the same name concurrently.
        jdbc.query("SELECT pg_advisory_xact_lock(hashtext('colegio-office-organizations'))", rs -> null);
        // The role may have been revoked since the request was authorized.
        if (!authz.canModerateUser(actorId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Moderator access is required.");
        }
        Boolean duplicate = jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM organizations
                                WHERE org_type IN ('UPRM_OFFICE', 'UPRM_DEPARTMENT')
                                  AND lower(regexp_replace(btrim(name), '\\s+', ' ', 'g')) = lower(?))
                """, Boolean.class, name);
        if (Boolean.TRUE.equals(duplicate)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "An office or department with this name already exists.");
        }
        Organization office = new Organization(name, type);
        office.setApprovalStatus(ApprovalStatus.APPROVED);
        office = organizations.saveAndFlush(office);
        audit.record(actorId, AuditAction.ORGANIZATION_CREATED, AuditTargetType.ORGANIZATION, office.getId());
        return new OfficeResponse(office.getId(), office.getName(), office.getOrgType(), 0);
    }
}
