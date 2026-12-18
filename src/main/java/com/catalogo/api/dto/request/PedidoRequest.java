package com.catalogo.api.dto.request;

import com.catalogo.api.enumeration.FormaDeEntrega;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record PedidoRequest(
        @NotBlank @Size(max = 2048) String turnstileToken,
        @NotBlank @Size(min = 2, max = 60) String nombre,
        @NotBlank @Size(max = 40) String telefono,
        @NotNull FormaDeEntrega formaDeEntrega,
        @Size(max = 200) String direccion,
        @Size(max = 500) String nota,
        @NotEmpty @Size(max = 50) @Valid List<@NotNull LineaDePedidoRequest> lineas,
        Double latitud,
        Double longitud) {
}
