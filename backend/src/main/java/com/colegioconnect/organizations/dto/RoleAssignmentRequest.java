package com.colegioconnect.organizations.dto;

import java.util.UUID;

import com.colegioconnect.organizations.entity.Role;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record RoleAssignmentRequest(
        @NotNull UUID userId,
        @NotNull @Schema(implementation = String.class, allowableValues = {"STUDENT", "INSTITUTIONAL", "MODERATOR"})
        Role role,
        @Schema(description = "Required only for INSTITUTIONAL. Must identify an approved UPRM office or department.")
        UUID organizationId) {
}