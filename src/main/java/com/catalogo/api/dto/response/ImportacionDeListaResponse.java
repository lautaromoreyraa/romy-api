package com.catalogo.api.dto.response;

import com.catalogo.api.enumeration.EstadoDeImportacion;
import java.time.Instant;

public record ImportacionDeListaResponse(
        Long id,
        EstadoDeImportacion estado,
        Instant iniciadaEn,
        Instant terminadaEn,
        SubidaDeListaResponse resultado,
        String error) {
}
