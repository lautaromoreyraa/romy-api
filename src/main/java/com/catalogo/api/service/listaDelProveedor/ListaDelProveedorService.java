package com.catalogo.api.service.listaDelProveedor;

import com.catalogo.api.dto.request.CargaDeArticulosRequest;
import com.catalogo.api.dto.response.CargaDeArticulosResponse;
import com.catalogo.api.dto.response.PaginaDeArticulosResponse;
import com.catalogo.api.dto.response.SubidaDeListaResponse;
import java.io.InputStream;

public interface ListaDelProveedorService {

    SubidaDeListaResponse subir(InputStream archivo, Long importacionId);

    PaginaDeArticulosResponse buscar(String buscar, int pagina, int tamanio);

    CargaDeArticulosResponse cargar(CargaDeArticulosRequest request);

    void recalcularPrecios();
}
