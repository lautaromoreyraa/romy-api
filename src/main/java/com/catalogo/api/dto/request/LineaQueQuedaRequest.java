package com.catalogo.api.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record LineaQueQuedaRequest(@NotNull Long lineaId, @NotNull @Min(1) Integer cantidad) {
}
