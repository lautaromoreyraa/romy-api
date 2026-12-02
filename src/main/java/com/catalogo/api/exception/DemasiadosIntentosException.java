package com.catalogo.api.exception;

public class DemasiadosIntentosException extends RuntimeException {

    public DemasiadosIntentosException() {
        super("Demasiados intentos. Probá de nuevo en 15 minutos.");
    }

    public DemasiadosIntentosException(String message) {
        super(message);
    }
}
