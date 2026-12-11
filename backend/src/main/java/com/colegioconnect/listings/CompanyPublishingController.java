package com.colegioconnect.listings;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/company/listings")
public class CompanyPublishingController {
    private final CompanyPublishing publishing;
    CompanyPublishingController(CompanyPublishing publishing) { this.publishing = publishing; }

    @GetMapping
    public List<CompanyPublishing.Entry> mine(Authentication auth,@RequestParam(required=false) UUID organizationId) {
        return publishing.mine(UUID.fromString(auth.getName()),organizationId);
    }
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UUID create(Authentication auth,@RequestParam(required=false) UUID organizationId,@Valid @RequestBody CompanyPublishing.Draft draft) {
        return publishing.create(UUID.fromString(auth.getName()),organizationId,draft);
    }
    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void edit(Authentication auth,@PathVariable UUID id,@Valid @RequestBody CompanyPublishing.Draft draft) {
        publishing.edit(UUID.fromString(auth.getName()),id,draft);
    }
    @PostMapping("/{id}/{action}")
    public ListingStatus transition(Authentication auth,@PathVariable UUID id,@PathVariable CompanyPublishing.Action action,
                                    @RequestParam(required=false) Instant deadline) {
        return publishing.transition(UUID.fromString(auth.getName()),id,action,deadline);
    }
}
