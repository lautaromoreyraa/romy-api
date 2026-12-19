package com.catalogo.api.service.listaDelProveedor;

import com.catalogo.api.dto.response.ImportacionDeListaResponse;
import java.util.Optional;

public interface ImportacionDeListaService {

    ImportacionDeListaResponse iniciar(Long proveedorId, byte[] archivo);

    Optional<ImportacionDeListaResponse> ultima(Long proveedorId);

    void marcarInterrumpidas();
}
