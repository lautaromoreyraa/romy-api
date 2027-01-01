package com.catalogo.api.service.precio;

import com.catalogo.api.dto.response.SincronizacionDePreciosResponse;
import java.util.List;

public interface SincronizacionDePreciosService {

    List<SincronizacionDePreciosResponse> sincronizar(Long proveedorId);

    void sincronizarSiVencio();
}
