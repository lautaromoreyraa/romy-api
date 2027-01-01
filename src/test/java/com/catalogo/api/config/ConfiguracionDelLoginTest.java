package com.catalogo.api.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;

class ConfiguracionDelLoginTest {

    private static Object propiedad(String archivo, String clave) throws IOException {
        List<PropertySource<?>> documentos =
                new YamlPropertySourceLoader().load(archivo, new ClassPathResource(archivo));
        return documentos.getFirst().getProperty(clave);
    }

    @Test
    void elOrigenDelPanelLocalEstaPermitidoPorDefectoYEnElEntornoDeEjemplo() throws IOException {
        var entorno = new Properties();
        try (var archivo = Files.newBufferedReader(Path.of(".env.example"))) {
            entorno.load(archivo);
        }
        String origen = "http://administracion.localhost:5173";
        String configuracion = String.valueOf(propiedad("application.yml", "app.cors.allowed-origins"));
        assertThat(new MockEnvironment().resolveRequiredPlaceholders(configuracion).split(",")).contains(origen);
        assertThat(entorno.getProperty("APP_CORS_ALLOWED_ORIGINS", "").split(",")).contains(origen);
    }

    @Test
    void elSecretoDeTurnstileSaleDeSuVariableSinValorPorDefecto() throws IOException {
        assertThat(String.valueOf(propiedad("application.yml", "app.turnstile.secret")))
                .isEqualTo("${TURNSTILE_SECRET_KEY}");
    }

    @Test
    void losHostnamesQueAceptaTurnstileSalenDeSuVariableConLocalhostParaDesarrollo() throws IOException {
        assertThat(String.valueOf(propiedad("application.yml", "app.turnstile.hostnames")))
                .isEqualTo("${TURNSTILE_HOSTNAMES:localhost}");
    }

    @Test
    void enDesarrolloTurnstileUsaLaClaveDePruebaQueSiempreAprueba() throws IOException {
        assertThat(String.valueOf(propiedad("application-dev.yml", "app.turnstile.secret")))
                .isEqualTo("1x0000000000000000000000000000000AA");
    }

    @Test
    void porDefectoSeBloqueaAlQuintoFalloDuranteQuinceMinutos() throws IOException {
        assertThat(String.valueOf(propiedad("application.yml", "app.login.intentos-maximos")))
                .isEqualTo("${LOGIN_INTENTOS_MAXIMOS:5}");
        assertThat(String.valueOf(propiedad("application.yml", "app.login.bloqueo")))
                .isEqualTo("${LOGIN_BLOQUEO:15m}");
    }

    @Test
    void porDefectoRecordarElDispositivoDuraTreintaDias() throws IOException {
        assertThat(String.valueOf(propiedad("application.yml", "app.jwt.dias-al-recordar")))
                .isEqualTo("${JWT_DIAS_AL_RECORDAR:30}");
    }

    @Test
    void sinRecordarElTokenSigueVenciendoALasOchoHoras() throws IOException {
        assertThat(String.valueOf(propiedad("application.yml", "app.jwt.expiration-hours")))
                .isEqualTo("${JWT_EXPIRATION_HOURS:8}");
    }
}
