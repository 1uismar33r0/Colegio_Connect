package com.colegioconnect.moderation;

import java.security.Principal;
import java.util.UUID;

import com.colegioconnect.moderation.AccountRestrictionService.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/accounts/{id}/restrictions")
@PreAuthorize("@authz.canModerate(authentication)")
public class AccountRestrictionController {
    private final AccountRestrictionService accounts;

    public AccountRestrictionController(AccountRestrictionService accounts) {
        this.accounts = accounts;
    }

    public record RestrictionRequest(@NotNull RestrictionAction action) {}

    @GetMapping
    public AccountRestrictions accountRestrictions(@PathVariable UUID id) {
        return accounts.read(id);
    }

    @PostMapping
    public AccountRestrictions changeRestriction(Principal actor, @PathVariable UUID id,
                                                @Valid @RequestBody RestrictionRequest body) {
        return accounts.change(UUID.fromString(actor.getName()), id, body.action());
    }
}
