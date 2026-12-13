package com.colegioconnect.listings;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;

/** Saved listings (#23). Only verified students; each student sees and changes only their own. */
@RestController
@RequestMapping("/api/me/saved-listings")
@PreAuthorize("@authz.canStudent(authentication)")
public class SavedListingController {

    @Schema(requiredProperties = {"saved"})
    public record SavedState(boolean saved) {
    }

    private final SavedListingService saved;

    public SavedListingController(SavedListingService saved) {
        this.saved = saved;
    }

    private static UUID user(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }

    @GetMapping
    @Operation(operationId = "listSavedListings", summary = "List my saved listings",
            description = "Newest save first; page starts at zero and size is 1 to 100. "
                    + "A saved listing that is no longer discoverable (closed, expired, hidden, "
                    + "or from a publisher that lost eligibility) has available=false and no "
                    + "listing content, so it can still be removed.")
    public List<SavedListing> list(@Parameter(hidden = true) Authentication authentication,
                                   @RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "20") int size) {
        return saved.list(user(authentication), page, size);
    }

    @GetMapping("/{listingId}")
    @Operation(operationId = "getSavedState", summary = "Whether I saved this listing")
    public SavedState state(@Parameter(hidden = true) Authentication authentication,
                            @PathVariable UUID listingId) {
        return new SavedState(saved.isSaved(user(authentication), listingId));
    }

    @PutMapping("/{listingId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "saveListing", summary = "Save a listing",
            description = "Idempotent. Only a listing the feed currently shows can be saved; "
                    + "anything else returns 404, the same as an unknown ID.")
    public void save(@Parameter(hidden = true) Authentication authentication,
                     @PathVariable UUID listingId) {
        saved.save(user(authentication), listingId);
    }

    @DeleteMapping("/{listingId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "unsaveListing", summary = "Remove a saved listing",
            description = "Idempotent and allowed in any listing state.")
    public void unsave(@Parameter(hidden = true) Authentication authentication,
                       @PathVariable UUID listingId) {
        saved.unsave(user(authentication), listingId);
    }
}
