package com.colegioconnect.listings;

import java.security.Principal;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/listings")
public class ListingReportController {
    private final ListingReportService reports;

    public ListingReportController(ListingReportService reports) {
        this.reports = reports;
    }

    public record ReportRequest(@NotBlank @Size(max = 500)
                                @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String reason) {}

    @PostMapping("/{listingId}/reports")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Report a discoverable listing", description = "The signed-in verified account may report a listing once. "
            + "A valid retry acknowledges the original report without changing its reason or reopening it.")
    public void reportListing(Principal principal, @PathVariable UUID listingId, @Valid @RequestBody ReportRequest body) {
        reports.receive(UUID.fromString(principal.getName()), listingId, body.reason().strip());
    }
}
