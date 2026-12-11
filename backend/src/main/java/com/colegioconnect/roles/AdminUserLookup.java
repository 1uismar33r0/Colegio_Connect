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

    public AdminUserLookup(UserRepository users, RoleAssignmentRepository assignments) {
        this.users = users;
        this.assignments = assignments;
    }

    @Transactional(readOnly = true)
    public AdminUserPageResponse search(String email, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be non-negative and size must be between 1 and 100");
        }
        String normalized = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
        if (normalized.length() > 254 || !normalized.matches("[^@\\s]+@[^@\\s]+")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A complete email address is required.");
        }
        Page<User> result = users.findByNormalizedEmail(normalized,
                PageRequest.of(page, size, Sort.by("email", "id")));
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
