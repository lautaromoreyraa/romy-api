package com.catalogo.api.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.precios")
public record PropiedadesDePlanillaDePrecios(String url, Duration vigencia) {

    private static final Duration VIGENCIA_POR_DEFECTO = Duration.ofMinutes(5);

    public PropiedadesDePlanillaDePrecios {
        if (vigencia == null) {
            vigencia = VIGENCIA_POR_DEFECTO;
        }
        if (url != null && !url.isBlank() && !url.strip().startsWith("https://")) {
            throw new IllegalArgumentException(
                    "PRECIOS_PLANILLA_URL tiene que empezar con https://: la planilla publicada de Google se sirve por https");
        }
    }

    public boolean configurada() {
        return url != null && !url.isBlank();
    }
}
