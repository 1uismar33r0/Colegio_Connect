package com.colegioconnect.listings;

import com.colegioconnect.audit.AuditAction;

public enum ListingModeration {
    APPROVE(ListingTransition.APPROVE, AuditAction.LISTING_APPROVED),
    REJECT(ListingTransition.REJECT, AuditAction.LISTING_REJECTED),
    HIDE(ListingTransition.HIDE, AuditAction.LISTING_HIDDEN),
    CLEAR(ListingTransition.CLEAR, AuditAction.LISTING_CLEARED),
    REMOVE(ListingTransition.REMOVE, AuditAction.LISTING_REMOVED);

    final ListingTransition transition;
    final AuditAction auditAction;

    ListingModeration(ListingTransition transition, AuditAction auditAction) {
        this.transition = transition;
        this.auditAction = auditAction;
    }
}
