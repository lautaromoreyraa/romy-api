package com.catalogo.api.exception;

public class MercadoPagoException extends RuntimeException {

    public MercadoPagoException() {
        super("Mercado Pago no respondió bien. Probá de nuevo en unos minutos.");
    }

    public MercadoPagoException(Throwable causa) {
        super("Mercado Pago no respondió bien. Probá de nuevo en unos minutos.", causa);
    }
}
