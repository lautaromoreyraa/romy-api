package com.catalogo.api.controller;

import com.catalogo.api.dto.response.SincronizacionDePreciosResponse;
import com.catalogo.api.service.precio.SincronizacionDePreciosService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/precios")
@RequiredArgsConstructor
public class AdminPrecioController {

    private final SincronizacionDePreciosService sincronizacionDePreciosService;

    @PostMapping("/sincronizar")
    public SincronizacionDePreciosResponse sincronizar() {
        return sincronizacionDePreciosService.sincronizar();
    }
}
