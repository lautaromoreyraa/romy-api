package com.catalogo.api.repository;

import com.catalogo.api.util.FilaDeLista;
import java.util.List;

public interface ArticuloDeProveedorPorLotesRepository {

    void reemplazarLista(Long proveedorId, List<FilaDeLista> filas);
}
