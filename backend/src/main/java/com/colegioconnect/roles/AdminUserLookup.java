package com.colegioconnect.roles;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.colegioconnect.accounts.entity.User;
import com.colegioconnect.accounts.repository.UserRepository;
import com.colegioconnect.organizations.entity.RoleAssignment;
import com.colegioconnect.organizations.repository.RoleAssignmentRepository;

@Service
public class AdminUserLookup {
    private final UserRepository users;
    private final RoleAssignmentRepository assignments;
    private final JdbcTemplate jdbc;

    public AdminUserLookup(UserRepository users, RoleAssignmentRepository assignments, JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.users = users;
        this.assignments = assignments;
    }

    public record OfficeOption(UUID id, String name) {}

    public List<OfficeOption> offices() {
        return jdbc.query("""
                SELECT id, name FROM organizations
                WHERE org_type IN ('UPRM_OFFICE','UPRM_DEPARTMENT') AND approval_status='APPROVED'
                ORDER BY name, id
                """, (row, index) -> new OfficeOption(row.getObject("id", UUID.class), row.getString("name")));
    }

    @Transactional(readOnly = true)
    public AdminUserResponse account(UUID id) {
        User user = users.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found."));
        return AdminUserResponse.from(user, assignments.findWithOrganizationByUserIdIn(List.of(id)));
    }

    @Transactional(readOnly = true)
    public AdminUserPageResponse search(String email, int page, int size) {
        if (page < 0 || page > 10000 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be between 0 and 10000 and size must be between 1 and 100");
        }
        String normalized = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
        if (normalized.length() > 254) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search text is too long.");
        }
        var bounds = PageRequest.of(page, size, Sort.by("email", "id"));
        Page<User> result = normalized.isEmpty() ? users.findAll(bounds) : users.searchDirectory(normalized, bounds);
        List<UUID> ids = result.getContent().stream().map(User::getId).toList();
        Map<UUID, List<RoleAssignment>> byUser = ids.isEmpty() ? Map.of()
                : assignments.findWithOrganizationByUserIdIn(ids).stream()
                        .collect(Collectors.groupingBy(value -> value.getUser().getId()));
        List<AdminUserResponse> items = result.getContent().stream()
                .map(user -> AdminUserResponse.from(user, byUser.getOrDefault(user.getId(), List.of())))
                .toList();
        return new AdminUserPageResponse(items, result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }
}
