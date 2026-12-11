package com.colegioconnect.listings;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;

@RestController
@RequestMapping("/api/admin")
public class ReviewQueueController {

    private final ReviewQueueService queue;

    public ReviewQueueController(ReviewQueueService queue) {
        this.queue = queue;
    }

    @GetMapping("/review-queue")
    @PreAuthorize("@authz.canModerate(authentication)")
    @Operation(summary = "Review pending companies, submissions, holds and reported listings",
            description = "Pending verification counts pending company profile checks "
                    + "in the existing approval queue. Results are paged "
                    + "and ordered by persisted receipt time and ID.")
    public ReviewQueueResponse find(@RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size,
                                    @RequestParam(defaultValue = "false") boolean reportedOnly) {
        return queue.find(page, size, reportedOnly);
    }
}
