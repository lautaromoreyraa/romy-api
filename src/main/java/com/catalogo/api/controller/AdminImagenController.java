package com.catalogo.api.controller;

import com.catalogo.api.dto.response.FirmaDeSubidaResponse;
import com.catalogo.api.service.foto.SubidaACloudinaryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/imagenes")
@RequiredArgsConstructor
public class AdminImagenController {

    private final SubidaACloudinaryService subidaACloudinaryService;

    @PostMapping("/firma")
    public FirmaDeSubidaResponse firmaDeSubida() {
        return subidaACloudinaryService.firmaDeSubida();
    }
}
