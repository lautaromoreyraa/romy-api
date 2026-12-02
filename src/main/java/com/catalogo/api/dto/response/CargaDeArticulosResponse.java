package com.catalogo.api.dto.response;

import java.util.List;

public record CargaDeArticulosResponse(
        int creados,
        List<String> yaCargados,
        List<String> noEstanEnLaLista,
        int fotosEnCola) {
}
