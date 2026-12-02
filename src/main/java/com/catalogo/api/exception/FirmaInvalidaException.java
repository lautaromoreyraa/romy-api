package com.catalogo.api.exception;

public class FirmaInvalidaException extends RuntimeException {

    public FirmaInvalidaException() {
        super("Firma inválida");
    }
}
