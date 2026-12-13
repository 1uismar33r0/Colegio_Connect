package com.colegioconnect.listings;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class InterestController {
    private final InterestService service;

    InterestController(InterestService service) {
        this.service = service;
    }

    public record InterestOffer(@NotNull UUID organizationId, @NotNull UUID projectId,
                                @NotBlank @Size(max=1500) String support) {}

    @GetMapping("/company/interests/organizations")
    public List<InterestService.Sponsor> sponsors(Authentication auth) {
        return service.sponsors(UUID.fromString(auth.getName()));
    }

    @PostMapping("/company/interests")
    @ResponseStatus(HttpStatus.CREATED)
    public UUID expressInterest(Authentication auth, @Valid @RequestBody InterestOffer offer) {
        return service.send(UUID.fromString(auth.getName()), offer.organizationId(), offer.projectId(), offer.support());
    }

    @GetMapping("/company/interests")
    public List<InterestService.InterestReceipt> sentInterests(Authentication auth, @RequestParam UUID organizationId,
                                                              @RequestParam(defaultValue="0") int page) {
        return service.sent(UUID.fromString(auth.getName()), organizationId, page);
    }

    @GetMapping("/student/interests")
    public List<InterestService.InterestReceipt> incomingInterests(Authentication auth,
                                                                  @RequestParam(defaultValue="0") int page) {
        return service.incoming(UUID.fromString(auth.getName()), page);
    }
}
