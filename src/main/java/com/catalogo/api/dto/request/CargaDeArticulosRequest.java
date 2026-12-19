package com.catalogo.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CargaDeArticulosRequest(
        @NotNull Long proveedorId,
        @NotEmpty @Size(max = 500) List<@NotBlank @Size(max = 20) String> codigos,
        @NotNull Long categoryId) {
}
