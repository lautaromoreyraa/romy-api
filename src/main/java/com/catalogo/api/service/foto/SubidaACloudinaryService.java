package com.catalogo.api.service.foto;

import com.catalogo.api.dto.response.FirmaDeSubidaResponse;

public interface SubidaACloudinaryService {

    boolean configurada();

    FirmaDeSubidaResponse firmaDeSubida();

    String subirDesdeUrl(String url, String publicId);
}
