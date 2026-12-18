package com.catalogo.api.service.adminAuth;

public interface LimiteDeIntentosService {

    boolean reservarIntento(String ip);

    void cancelarReserva(String ip);

    void liberarIntento(String ip);
}
