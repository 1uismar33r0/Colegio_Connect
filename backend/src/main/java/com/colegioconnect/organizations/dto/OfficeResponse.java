package com.colegioconnect.organizations.dto;

import java.util.UUID;

import com.colegioconnect.organizations.entity.OrgType;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"id", "name", "type", "members"})
public record OfficeResponse(
        UUID id,
        String name,
        @Schema(implementation = String.class, allowableValues = {"UPRM_OFFICE", "UPRM_DEPARTMENT"})
        OrgType type,
        @Schema(description = "Accounts that currently hold the institutional role for this office.")
        long members) {
}
