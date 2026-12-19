package com.catalogo.api.mapper.listaDelProveedor;

import com.catalogo.api.domain.ImportacionDeLista;
import com.catalogo.api.dto.response.ImportacionDeListaResponse;
import com.catalogo.api.dto.response.SubidaDeListaResponse;
import java.util.List;

public interface ImportacionDeListaMapper {

    ImportacionDeListaResponse aRespuesta(ImportacionDeLista importacion, SubidaDeListaResponse resultado);

    SubidaDeListaResponse aResultado(ImportacionDeLista importacion);

    SubidaDeListaResponse aResultado(int articulos, int actualizados, int sinCambios, int fuera, List<Integer> invalidas);
}
