package com.catalogo.api.dto.request;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank String username,
        @NotBlank String password,
        @NotBlank String turnstileToken,
        Boolean recordar) {

    public boolean recordarDispositivo() {
        return Boolean.TRUE.equals(recordar);
    }
}
