package com.catalogo.api.dto.response;

import java.util.List;

public record SincronizacionDePreciosResponse(
        int actualizados,
        int sinCambios,
        List<String> codigosSinProducto,
        List<Integer> filasInvalidas) {
}
