package com.colegioconnect.organizations.dto;

import java.util.UUID;

import com.colegioconnect.organizations.entity.Role;

import jakarta.validation.constraints.NotNull;

// Scoped roles require an organization. MODERATOR is global.
public record RoleAssignmentRequest(@NotNull UUID userId, @NotNull Role role, UUID organizationId) {
}