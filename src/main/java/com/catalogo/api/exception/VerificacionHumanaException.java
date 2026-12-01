package com.catalogo.api.exception;

public class VerificacionHumanaException extends RuntimeException {

    private static final String MENSAJE =
            "No pudimos verificar que seas una persona. Recargá la página y probá de nuevo.";

    public VerificacionHumanaException() {
        super(MENSAJE);
    }

    public VerificacionHumanaException(Throwable causa) {
        super(MENSAJE, causa);
    }
}
