package com.colegioconnect.roles;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserLookupController {

    private final AdminUserLookup service;

    public AdminUserLookupController(AdminUserLookup service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("@authz.canModerate(authentication)")
    @Operation(summary = "Find a user by exact email for role administration")
    public AdminUserPageResponse search(@RequestParam String email,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        return service.search(email, page, size);
    }
}
