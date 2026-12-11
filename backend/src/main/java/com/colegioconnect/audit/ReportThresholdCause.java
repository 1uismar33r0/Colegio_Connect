package com.colegioconnect.audit;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public record ReportThresholdCause(UUID triggeringReportId, int qualifyingCount,
                                   @Column(name = "report_threshold") int threshold, int policyVersion) {}
