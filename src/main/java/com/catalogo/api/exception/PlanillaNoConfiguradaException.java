package com.catalogo.api.exception;

public class PlanillaNoConfiguradaException extends RuntimeException {

    public PlanillaNoConfiguradaException() {
        super("La planilla de precios no está configurada");
    }

    protected PlanillaNoConfiguradaException(String mensaje) {
        super(mensaje);
    }
}
