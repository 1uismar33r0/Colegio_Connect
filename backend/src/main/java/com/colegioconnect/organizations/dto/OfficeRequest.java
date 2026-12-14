package com.colegioconnect.organizations.dto;

import com.colegioconnect.organizations.entity.OrgType;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A new UPRM office or department. Companies register themselves and are approved instead. */
public record OfficeRequest(
        @NotBlank @Size(max = 255) String name,
        @NotNull @Schema(implementation = String.class, allowableValues = {"UPRM_OFFICE", "UPRM_DEPARTMENT"})
        OrgType type) {
}
