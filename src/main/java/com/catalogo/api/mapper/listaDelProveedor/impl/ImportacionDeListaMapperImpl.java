package com.catalogo.api.mapper.listaDelProveedor.impl;

import com.catalogo.api.domain.ImportacionDeLista;
import com.catalogo.api.dto.response.ImportacionDeListaResponse;
import com.catalogo.api.dto.response.SubidaDeListaResponse;
import com.catalogo.api.enumeration.EstadoDeImportacion;
import com.catalogo.api.mapper.listaDelProveedor.ImportacionDeListaMapper;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class ImportacionDeListaMapperImpl implements ImportacionDeListaMapper {

    @Override
    public SubidaDeListaResponse aResultado(int articulos, int actualizados, int sinCambios, int fuera, List<Integer> invalidas) {
        return new SubidaDeListaResponse(articulos, actualizados, sinCambios, fuera, invalidas);
    }

    @Override
    public ImportacionDeListaResponse aRespuesta(ImportacionDeLista importacion) {
        SubidaDeListaResponse resultado = importacion.getEstado() == EstadoDeImportacion.TERMINADA
                ? aResultado(
                        valor(importacion.getArticulosEnLista()),
                        valor(importacion.getPreciosActualizados()),
                        valor(importacion.getPreciosSinCambios()),
                        valor(importacion.getProductosFueraDeLaLista()),
                        filas(importacion.getFilasInvalidas()))
                : null;
        return new ImportacionDeListaResponse(importacion.getId(), importacion.getEstado(), importacion.getIniciadaEn(),
                importacion.getTerminadaEn(), resultado, importacion.getError());
    }

    private static int valor(Integer numero) {
        return numero == null ? 0 : numero;
    }

    private static List<Integer> filas(String texto) {
        if (texto == null || texto.isBlank()) {
            return List.of();
        }
        return Arrays.stream(texto.split(",")).map(String::strip).map(Integer::valueOf).toList();
    }
}
