package com.colegioconnect.listings;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/institution/listings")
public class OfficePublishingController {
    private final OfficePublishing publishing;

    OfficePublishingController(OfficePublishing publishing) {
        this.publishing = publishing;
    }

    @GetMapping
    public List<OfficePublishing.OfficeEntry> officeListings(Authentication auth, @RequestParam(required = false) UUID organizationId) {
        return publishing.mine(UUID.fromString(auth.getName()), organizationId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UUID createOfficeDraft(Authentication auth, @RequestParam(required = false) UUID organizationId,
                       @Valid @RequestBody OfficePublishing.OfficeDraft draft) {
        return publishing.create(UUID.fromString(auth.getName()), organizationId, draft);
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void editOfficeDraft(Authentication auth, @PathVariable UUID id, @Valid @RequestBody OfficePublishing.OfficeDraft draft) {
        publishing.edit(UUID.fromString(auth.getName()), id, draft);
    }

    @PostMapping("/{id}/{action}")
    public ListingStatus transitionOfficeListing(Authentication auth, @PathVariable UUID id,
                                    @PathVariable OfficePublishing.Action action,
                                    @RequestParam(required = false) Instant deadline) {
        return publishing.transition(UUID.fromString(auth.getName()), id, action, deadline);
    }
}
