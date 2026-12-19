package com.catalogo.api.dto.response;

import java.util.List;

public record SincronizacionDePreciosResponse(
        Long proveedorId,
        String nombre,
        int actualizados,
        int sinCambios,
        List<String> codigosSinProducto,
        List<Integer> filasInvalidas,
        String error) {

    public SincronizacionDePreciosResponse(Long proveedorId, String nombre, int actualizados, int sinCambios,
            List<String> codigosSinProducto, List<Integer> filasInvalidas) {
        this(proveedorId, nombre, actualizados, sinCambios, codigosSinProducto, filasInvalidas, null);
    }
}
