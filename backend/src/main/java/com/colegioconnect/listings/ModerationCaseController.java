package com.colegioconnect.listings;

import java.security.Principal;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/listings/{id}/moderation")
@PreAuthorize("@authz.canModerate(authentication)")
public class ModerationCaseController {
    private final ModerationCaseService cases;

    public ModerationCaseController(ModerationCaseService cases) {
        this.cases = cases;
    }

    @Schema(requiredProperties = {"action", "revision"})
    public record ListingDecision(@NotNull ListingModeration action, @NotBlank String revision) {}
    @Schema(requiredProperties = {"status"})
    public record DecisionResult(ListingStatus status) {}

    @GetMapping
    public ModerationCaseService.ModerationCase reviewListing(@PathVariable UUID id) {
        return cases.read(id);
    }

    @PostMapping
    public DecisionResult decideListing(Principal actor, @PathVariable UUID id, @Valid @RequestBody ListingDecision body) {
        return new DecisionResult(cases.decide(UUID.fromString(actor.getName()), id, body.action(), body.revision()));
    }
}
