package com.catalogo.api.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

class PropiedadesDePlanillaDePreciosTest {

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(PropiedadesDePlanillaDePrecios.class)
    static class ConPropiedades {
    }

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withUserConfiguration(ConPropiedades.class);

    @Test
    void esUnRecordDeConfigurationPropertiesConPrefijoAppPrecios() {
        assertThat(PropiedadesDePlanillaDePrecios.class.isRecord()).isTrue();
        ConfigurationProperties anotacion = PropiedadesDePlanillaDePrecios.class.getAnnotation(ConfigurationProperties.class);
        assertThat(anotacion).isNotNull();
        assertThat(anotacion.value().isEmpty() ? anotacion.prefix() : anotacion.value()).isEqualTo("app.precios");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    void sinUrlNoEstaConfigurada(String url) {
        assertThat(new PropiedadesDePlanillaDePrecios(url, Duration.ofMinutes(5)).configurada()).isFalse();
    }

    @Test
    void conUrlEstaConfigurada() {
        PropiedadesDePlanillaDePrecios propiedades = new PropiedadesDePlanillaDePrecios(
                "https://docs.google.com/spreadsheets/d/e/planilla/pub?output=csv", Duration.ofMinutes(5));

        assertThat(propiedades.configurada()).isTrue();
    }

    @Test
    void laAplicacionArrancaSinUrlYQuedaSinConfigurar() {
        contexto.withPropertyValues("app.precios.url=", "app.precios.vigencia=5m")
                .run(arrancado -> {
                    assertThat(arrancado).hasNotFailed();
                    assertThat(arrancado.getBean(PropiedadesDePlanillaDePrecios.class).configurada()).isFalse();
                });
    }

    @Test
    void laAplicacionArrancaConUnaUrlHttps() {
        contexto.withPropertyValues(
                        "app.precios.url=https://docs.google.com/spreadsheets/d/e/planilla/pub?output=csv",
                        "app.precios.vigencia=5m")
                .run(arrancado -> {
                    assertThat(arrancado).hasNotFailed();
                    PropiedadesDePlanillaDePrecios propiedades = arrancado.getBean(PropiedadesDePlanillaDePrecios.class);
                    assertThat(propiedades.configurada()).isTrue();
                    assertThat(propiedades.url()).isEqualTo("https://docs.google.com/spreadsheets/d/e/planilla/pub?output=csv");
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://docs.google.com/spreadsheets/d/e/planilla/pub?output=csv",
            "ftp://docs.google.com/planilla.csv",
            "docs.google.com/spreadsheets/d/e/planilla/pub?output=csv",
            "file:///etc/passwd"
    })
    void unaUrlQueNoEmpiezaConHttpsHaceFallarElArranque(String url) {
        contexto.withPropertyValues("app.precios.url=" + url, "app.precios.vigencia=5m")
                .run(arrancado -> assertThat(arrancado).hasFailed());
    }

    @Test
    void laVigenciaSeLeeComoDuracion() {
        contexto.withPropertyValues("app.precios.url=", "app.precios.vigencia=90s")
                .run(arrancado -> assertThat(arrancado.getBean(PropiedadesDePlanillaDePrecios.class).vigencia())
                        .isEqualTo(Duration.ofSeconds(90)));
    }

    @Test
    void applicationYmlLeeLaUrlYLaVigenciaDeVariablesConLosDefaultsDelSpec() throws IOException {
        List<PropertySource<?>> documentos = new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yml"));
        PropertySource<?> base = documentos.getFirst();

        assertThat(String.valueOf(base.getProperty("app.precios.url"))).isEqualTo("${PRECIOS_PLANILLA_URL:}");
        assertThat(String.valueOf(base.getProperty("app.precios.vigencia"))).isEqualTo("${PRECIOS_PLANILLA_VIGENCIA:5m}");
    }

    @Test
    void conLosDefaultsDeApplicationYmlLaVigenciaEsDeCincoMinutosYNoHayPlanilla() {
        contexto.withPropertyValues("app.precios.url=${PRECIOS_PLANILLA_URL_DE_PRUEBA_INEXISTENTE:}",
                        "app.precios.vigencia=${PRECIOS_PLANILLA_VIGENCIA_DE_PRUEBA_INEXISTENTE:5m}")
                .run(arrancado -> {
                    assertThat(arrancado).hasNotFailed();
                    PropiedadesDePlanillaDePrecios propiedades = arrancado.getBean(PropiedadesDePlanillaDePrecios.class);
                    assertThat(propiedades.vigencia()).isEqualTo(Duration.ofMinutes(5));
                    assertThat(propiedades.configurada()).isFalse();
                });
    }
}
