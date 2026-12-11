package com.colegioconnect.listings;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static com.colegioconnect.listings.ListingStatus.*;

enum ListingTransition {
    SUBMIT_FOR_REVIEW(DRAFT, IN_REVIEW),
    PUBLISH_TRUSTED(DRAFT, PUBLISHED),
    APPROVE(IN_REVIEW, PUBLISHED),
    REJECT(IN_REVIEW, REJECTED),
    REOPEN_DRAFT(REJECTED, DRAFT),
    CLOSE(PUBLISHED, CLOSED),
    RENEW(CLOSED, PUBLISHED),
    HIDE(PUBLISHED, HIDDEN),
    CLEAR(HIDDEN, PUBLISHED),
    REMOVE(HIDDEN, REMOVED);

    final ListingStatus from;
    final ListingStatus to;

    ListingTransition(ListingStatus from, ListingStatus to) {
        this.from = from;
        this.to = to;
    }

    ListingStatus apply(ListingStatus current) {
        if (current != from) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Action requires listing state " + from);
        }
        return to;
    }
}
