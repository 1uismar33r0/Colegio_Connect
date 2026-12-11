package com.colegioconnect.audit;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

public record AuditEventResponse(
        UUID id,
        @Schema(nullable = true) UUID actorId,
        AuditActorKind actorKind,
        AuditAction action,
        AuditTargetType targetType,
        UUID targetId,
        Instant occurredAt,
        @JsonInclude(JsonInclude.Include.NON_NULL) ReportThresholdCause reportCause) {

    static AuditEventResponse from(AuditEvent event) {
        return new AuditEventResponse(
                event.getId(),
                event.getActorId(),
                event.getActorKind(),
                event.getAction(),
                event.getTargetType(),
                event.getTargetId(),
                event.getOccurredAt(),
                event.getReportCause());
    }
}
