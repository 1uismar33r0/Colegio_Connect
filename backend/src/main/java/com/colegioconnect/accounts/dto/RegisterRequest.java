package com.colegioconnect.accounts.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(

    @NotBlank 
    @Size(max = 255)
    @Email 
    String email,

    @NotBlank
    @Size (min = 8, max = 64)
    String password,

    @Valid Company company
) {
    public record Company(@NotBlank @Size(max = 255) String name,
                          @NotBlank @Size(max = 1000) String description) {}
}
