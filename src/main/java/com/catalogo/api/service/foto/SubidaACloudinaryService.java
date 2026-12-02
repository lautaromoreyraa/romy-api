package com.catalogo.api.service.foto;

public interface SubidaACloudinaryService {

    boolean configurada();

    String subirDesdeUrl(String url, String publicId);
}
