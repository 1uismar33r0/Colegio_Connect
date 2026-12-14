package com.colegioconnect.organizations.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.colegioconnect.organizations.dto.OfficeRequest;
import com.colegioconnect.organizations.dto.OfficeResponse;
import com.colegioconnect.organizations.service.OfficeOrganizationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin/organizations/offices")
@PreAuthorize("@authz.canModerate(authentication)")
public class OfficeOrganizationController {

    private final OfficeOrganizationService offices;

    public OfficeOrganizationController(OfficeOrganizationService offices) {
        this.offices = offices;
    }

    @GetMapping
    @Operation(operationId = "listOfficeOrganizations", summary = "List UPRM offices and departments",
            description = "Approved office and department records, by name, with their institutional member count.")
    public List<OfficeResponse> list() {
        return offices.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "createOfficeOrganization", summary = "Create a UPRM office or department",
            description = "The record is approved on creation and audited as ORGANIZATION_CREATED. Nobody gains "
                    + "access until a moderator assigns the institutional role. A name that matches an existing "
                    + "office or department, ignoring case and extra spaces, returns 409.")
    public OfficeResponse create(@Valid @RequestBody OfficeRequest request,
                                 @Parameter(hidden = true) Authentication authentication) {
        return offices.create(UUID.fromString(authentication.getName()), request);
    }
}
