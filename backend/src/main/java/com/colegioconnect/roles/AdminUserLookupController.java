package com.colegioconnect.roles;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;

@RestController
@PreAuthorize("@authz.canModerate(authentication)")
@RequestMapping("/api/admin/users")
public class AdminUserLookupController {

    private final AdminUserLookup service;

    private final AccountInvitations invitations;

    public AdminUserLookupController(AdminUserLookup service, AccountInvitations invitations) {
        this.service = service;
        this.invitations = invitations;
    }

    public record Invitation(@NotBlank @Email @Size(max = 254) String email) {}

    @PostMapping("/invitations")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Invite a new UPRM member to register. Existing or recently invited addresses are ignored.")
    public void invite(@Valid @RequestBody Invitation invitation) {
        invitations.invite(invitation.email());
    }

    @GetMapping("/offices")
    public List<AdminUserLookup.OfficeOption> offices() {
        return service.offices();
    }

    @GetMapping("/{id}")
    public AdminUserResponse account(@PathVariable UUID id) {
        return service.account(id);
    }

    @GetMapping
    @Operation(summary = "List accounts or filter by a literal email fragment")
    public AdminUserPageResponse search(@RequestParam(defaultValue = "") String email,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        return service.search(email, page, size);
    }
}
