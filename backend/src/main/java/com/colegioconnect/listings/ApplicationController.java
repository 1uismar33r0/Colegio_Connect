package com.colegioconnect.listings;

import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import com.colegioconnect.listings.ApplicationService.*;

@RestController
@RequestMapping("/api")
public class ApplicationController {
    public record Offer(@NotBlank String email) {}
    public record Answer(@NotNull Decision decision, String email) {}
    private final ApplicationService applications;
    public ApplicationController(ApplicationService applications) { this.applications=applications; }
    private UUID user(Authentication auth) { return UUID.fromString(auth.getName()); }

    @GetMapping("/student/application-profile")
    public Fields profile(Authentication auth) { return applications.profile(user(auth)); }
    @PutMapping("/student/application-profile") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void profile(Authentication auth,@RequestBody Fields fields) { applications.saveProfile(user(auth),fields); }
    @PostMapping("/listings/{listing}/applications")
    public UUID apply(Authentication auth,@PathVariable UUID listing,@RequestBody Fields fields) {
        return applications.apply(user(auth),listing,fields);
    }
    @GetMapping("/student/applications")
    public List<Receipt> mine(Authentication auth) { return applications.mine(user(auth)); }
    @PostMapping("/student/applications/{id}/withdraw") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void withdraw(Authentication auth,@PathVariable UUID id) { applications.withdraw(user(auth),id); }
    @GetMapping("/company/listings/{listing}/applicants")
    public List<Receipt> applicants(Authentication auth,@PathVariable UUID listing) {
        return applications.applicants(user(auth),listing, TrustLabel.APPROVED_EXTERNAL_COMPANY);
    }
    @GetMapping("/company/listings/{listing}/applicants/{id}")
    public Receipt applicant(Authentication auth,@PathVariable UUID listing,@PathVariable UUID id) {
        return applications.applicant(user(auth),listing,id, TrustLabel.APPROVED_EXTERNAL_COMPANY);
    }
    @PostMapping("/company/listings/{listing}/applicants/{id}/request-contact") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void request(Authentication auth,@PathVariable UUID listing,@PathVariable UUID id,@Valid @RequestBody Offer offer) {
        applications.request(user(auth),listing,id,offer.email(), TrustLabel.APPROVED_EXTERNAL_COMPANY);
    }
    // Office and department publishers (#33). Same checks: original poster with a current office role.
    @GetMapping("/institution/listings/{listing}/applicants")
    public List<Receipt> officeApplicants(Authentication auth,@PathVariable UUID listing) {
        return applications.applicants(user(auth),listing, TrustLabel.VERIFIED_UPRM_INSTITUTION);
    }
    @GetMapping("/institution/listings/{listing}/applicants/{id}")
    public Receipt officeApplicant(Authentication auth,@PathVariable UUID listing,@PathVariable UUID id) {
        return applications.applicant(user(auth),listing,id, TrustLabel.VERIFIED_UPRM_INSTITUTION);
    }
    @PostMapping("/institution/listings/{listing}/applicants/{id}/request-contact") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void officeRequestContact(Authentication auth,@PathVariable UUID listing,@PathVariable UUID id,@Valid @RequestBody Offer offer) {
        applications.request(user(auth),listing,id,offer.email(), TrustLabel.VERIFIED_UPRM_INSTITUTION);
    }
    @PostMapping("/student/applications/{id}/decision") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void decision(Authentication auth,@PathVariable UUID id,@Valid @RequestBody Answer answer) {
        applications.decide(user(auth),id,answer.decision(),answer.email());
    }
}
