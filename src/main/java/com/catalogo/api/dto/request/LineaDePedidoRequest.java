package com.catalogo.api.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record LineaDePedidoRequest(
        @NotNull Long productoId,
        @Size(max = 20) List<@NotNull Long> varianteIds,
        @NotNull @Min(1) @Max(99) Integer cantidad) {

    public LineaDePedidoRequest {
        if (varianteIds == null) {
            varianteIds = List.of();
        }
    }
}
