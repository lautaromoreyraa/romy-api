package com.catalogo.api.dto.response;

import java.util.List;

public record SubidaDeListaResponse(
        int articulosEnLista,
        int preciosActualizados,
        int preciosSinCambios,
        int productosFueraDeLaLista,
        List<Integer> filasInvalidas,
        int fotosEnCola) {
}
