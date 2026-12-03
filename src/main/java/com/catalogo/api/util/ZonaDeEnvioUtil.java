package com.catalogo.api.util;

public final class ZonaDeEnvioUtil {

    private static final double OESTE = -59.08;
    private static final double SUR = -27.56;
    private static final double ESTE = -58.86;
    private static final double NORTE = -27.36;

    private ZonaDeEnvioUtil() {
    }

    public static boolean dentroDelGranResistencia(double latitud, double longitud) {
        return latitud >= SUR && latitud <= NORTE && longitud >= OESTE && longitud <= ESTE;
    }
}
