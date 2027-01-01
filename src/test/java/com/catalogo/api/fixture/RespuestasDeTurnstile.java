package com.catalogo.api.fixture;

public final class RespuestasDeTurnstile {

    public static final String CON_CLAVE_DE_PRUEBA = """
            {"challenge_ts":"2027-01-01T12:00:00.000Z","error-codes":[],"hostname":"example.com",
             "metadata":{"result_with_testing_key":true},"success":true}
            """;

    public static final String FALLIDA_CON_CLAVE_DE_PRUEBA = """
            {"success":false,"metadata":{"result_with_testing_key":true}}
            """;

    private RespuestasDeTurnstile() {
    }
}
