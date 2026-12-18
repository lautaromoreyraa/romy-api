package com.catalogo.api.util;

import java.util.Collection;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public final class TurnstileUtil {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private TurnstileUtil() {
    }

    public static boolean aprobado(String respuestaDeSiteverify, Collection<String> hostnames, String accion) {
        if (respuestaDeSiteverify == null || accion == null || hostnames == null) {
            return false;
        }
        try {
            JsonNode respuesta = JSON.readTree(respuestaDeSiteverify);
            JsonNode success = respuesta.path("success");
            JsonNode hostname = respuesta.path("hostname");
            JsonNode action = respuesta.path("action");
            return success.isBoolean() && success.asBoolean()
                    && hostname.isString() && action.isString()
                    && accion.equals(action.asString())
                    && hostnames.stream().anyMatch(host -> hostname.asString().equalsIgnoreCase(host));
        } catch (JacksonException e) {
            return false;
        }
    }
}
