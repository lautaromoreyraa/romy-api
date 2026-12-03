package com.catalogo.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.math.BigDecimal;
import java.util.List;

public record ConfirmacionDePedidoRequest(
        @NotEmpty @Valid List<LineaQueQuedaRequest> lineas,
        BigDecimal costoDeEnvio) {
}
