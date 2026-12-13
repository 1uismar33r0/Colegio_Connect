package com.colegioconnect.listings;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.colegioconnect.organizations.entity.ApprovalStatus;
import com.colegioconnect.organizations.entity.OrgType;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PublisherProfilesController {
    private final DashboardAccess access;
    private final NamedParameterJdbcTemplate jdbc;

    PublisherProfilesController(DashboardAccess access, NamedParameterJdbcTemplate jdbc) {
        this.access = access;
        this.jdbc = jdbc;
    }

    @Schema(requiredProperties={"id","name","type"})
    public record PublisherProfile(UUID id, String name, OrgType type,
                                   @Schema(nullable=true) ApprovalStatus approval,
                                   @Schema(nullable=true) String description) {}

    @GetMapping("/api/me/publisher-profiles")
    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public List<PublisherProfile> publisherProfiles(Authentication auth) {
        var ids = access.publisherIds(UUID.fromString(auth.getName()));
        return jdbc.query("""
                SELECT o.id,o.name,o.org_type,o.approval_status,d.description
                  FROM organizations o LEFT JOIN company_registration_details d
                    ON o.org_type='EXTERNAL_COMPANY' AND d.organization_id=o.id
                 WHERE o.id IN (:ids) ORDER BY o.name,o.id
                """, Map.of("ids",ids), (r,n) -> {
            var type = OrgType.valueOf(r.getString("org_type"));
            return new PublisherProfile(r.getObject("id",UUID.class),r.getString("name"),type,
                    type == OrgType.EXTERNAL_COMPANY ? ApprovalStatus.valueOf(r.getString("approval_status")) : null,
                    r.getString("description"));
        });
    }
}
