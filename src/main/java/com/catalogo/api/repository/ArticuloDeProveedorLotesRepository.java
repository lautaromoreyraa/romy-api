package com.catalogo.api.repository;

import com.catalogo.api.util.FilaDeLista;
import java.util.List;

public interface ArticuloDeProveedorLotesRepository {

    void reemplazarLista(List<FilaDeLista> filas);
}
