package com.colegioconnect.audit;

import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private final AuditEventRepository auditEventRepository;

    public AuditService(AuditEventRepository auditEventRepository) {
        this.auditEventRepository = auditEventRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordBootstrap(UUID userId) {
        auditEventRepository.save(AuditEvent.bootstrap(userId));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public UUID recordAutomaticHide(UUID listingId, ReportThresholdCause cause) {
        // The participating JDBC report rows reference this event before the transaction commits.
        return auditEventRepository.saveAndFlush(AuditEvent.automaticHide(listingId, cause)).getId();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public UUID record(UUID actorId, AuditAction action, AuditTargetType targetType, UUID targetId) {
        AuditEvent event = auditEventRepository.save(new AuditEvent(actorId, action, targetType, targetId, Instant.now()));
        // Manual holds link the reviewed reports to this event through JDBC before commit.
        if (action == AuditAction.LISTING_HIDDEN) auditEventRepository.flush();
        return event.getId();
    }
}
