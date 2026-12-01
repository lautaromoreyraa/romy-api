package com.catalogo.api.service.adminAuth;

public interface LimiteDeIntentosService {

    void exigirNoBloqueada(String ip);

    void registrarFallo(String ip);

    void registrarExito(String ip);
}
