package com.catalogo.api.service.precio;

import com.catalogo.api.dto.response.SincronizacionDePreciosResponse;

public interface SincronizacionDePreciosService {

    SincronizacionDePreciosResponse sincronizar();

    void sincronizarSiVencio();
}
