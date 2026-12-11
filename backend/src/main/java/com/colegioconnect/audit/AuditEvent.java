package com.colegioconnect.audit;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Embedded;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "audit_log")
public class AuditEvent {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(name = "actor_id", updatable = false)
    private UUID actorId;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_kind", nullable = false, updatable = false)
    private AuditActorKind actorKind;

    @Embedded
    private ReportThresholdCause reportCause;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private AuditAction action;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, updatable = false)
    private AuditTargetType targetType;

    @Column(name = "target_id", nullable = false, updatable = false)
    private UUID targetId;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    protected AuditEvent() {
        // Required by JPA
    }

    AuditEvent(UUID actorId, AuditAction action, AuditTargetType targetType,
               UUID targetId, Instant occurredAt) {
        this.actorId = actorId;
        this.actorKind = AuditActorKind.USER;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.occurredAt = occurredAt;
    }

    static AuditEvent bootstrap(UUID userId) {
        AuditEvent event = new AuditEvent(null, AuditAction.ROLE_ASSIGNED, AuditTargetType.USER, userId, Instant.now());
        event.actorKind = AuditActorKind.SYSTEM;
        return event;
    }

    static AuditEvent automaticHide(UUID listingId, ReportThresholdCause cause) {
        AuditEvent event = new AuditEvent(null, AuditAction.LISTING_AUTO_HIDDEN, AuditTargetType.LISTING,
                listingId, Instant.now());
        event.actorKind = AuditActorKind.SYSTEM;
        event.reportCause = cause;
        return event;
    }

    public UUID getId() { return id; }
    public AuditActorKind getActorKind() { return actorKind; }
    public ReportThresholdCause getReportCause() { return reportCause; }
    public UUID getActorId() { return actorId; }
    public AuditAction getAction() { return action; }
    public AuditTargetType getTargetType() { return targetType; }
    public UUID getTargetId() { return targetId; }
    public Instant getOccurredAt() { return occurredAt; }
}
