package com.catalogo.api.service.adminAuth;

public interface VerificacionHumanaService {

    void verificar(String token, String ip);
}
