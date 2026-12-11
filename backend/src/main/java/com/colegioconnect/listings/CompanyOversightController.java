package com.colegioconnect.listings;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin/companies")
@PreAuthorize("@authz.canModerate(authentication)")
public class CompanyOversightController {
    private final JdbcTemplate jdbc;

    public CompanyOversightController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Schema(requiredProperties = {"id", "name", "status"})
    public record CompanySummary(UUID id, String name, String status) {}

    @Schema(requiredProperties = {"id", "title", "status", "reviewable"})
    public record CompanyListingSummary(UUID id, String title, String status, boolean reviewable) {}

    private long offset(int page) {
        if (page < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page");
        return 20L * page;
    }

    @GetMapping
    public List<CompanySummary> companies(@RequestParam(defaultValue = "0") int page) {
        return jdbc.query("""
                SELECT id, name, approval_status FROM organizations WHERE org_type = 'EXTERNAL_COMPANY'
                ORDER BY name, id LIMIT 20 OFFSET ?
                """, (rs, row) -> new CompanySummary(rs.getObject("id", UUID.class),
                rs.getString("name"), rs.getString("approval_status")), offset(page));
    }

    @GetMapping("/{id}/listings")
    public List<CompanyListingSummary> listings(@PathVariable UUID id, @RequestParam(defaultValue = "0") int page) {
        return jdbc.query("""
                SELECT l.id, l.title, l.status, (l.status IN ('IN_REVIEW', 'HIDDEN') OR EXISTS (
                    SELECT 1 FROM listing_reports r WHERE r.listing_id = l.id AND r.status = 'OPEN'
                )) AS reviewable
                FROM listings l JOIN organizations o ON o.id = l.organization_id
                WHERE o.id = ? AND o.org_type = 'EXTERNAL_COMPANY' AND l.status <> 'DRAFT'
                ORDER BY l.title, l.id LIMIT 20 OFFSET ?
                """, (rs, row) -> new CompanyListingSummary(rs.getObject("id", UUID.class),
                rs.getString("title"), rs.getString("status"), rs.getBoolean("reviewable")), id, offset(page));
    }
}
