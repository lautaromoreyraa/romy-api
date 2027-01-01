package com.catalogo.api.service.verificacionHumana;

public interface VerificacionHumanaService {

    void verificar(String token, String ip, String accion);
}
