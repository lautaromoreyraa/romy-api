package com.catalogo.api.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.util.unit.DataSize;

class ConfiguracionDeLaListaDelProveedorTest {

    private static final Pattern VARIABLE_CON_DEFAULT = Pattern.compile("\\$\\{[A-Z0-9_]+:(.*)}");

    private static EnumerablePropertySource<?> applicationYml() throws IOException {
        List<PropertySource<?>> documentos =
                new YamlPropertySourceLoader().load("application.yml", new ClassPathResource("application.yml"));
        return (EnumerablePropertySource<?>) documentos.getFirst();
    }

    private static List<String> valores() throws IOException {
        EnumerablePropertySource<?> fuente = applicationYml();
        return Arrays.stream(fuente.getPropertyNames())
                .map(nombre -> String.valueOf(fuente.getProperty(nombre)))
                .toList();
    }

    private static DataSize tamanio(String clave) throws IOException {
        String valor = String.valueOf(applicationYml().getProperty(clave));
        Matcher conDefault = VARIABLE_CON_DEFAULT.matcher(valor);
        return DataSize.parse(conDefault.matches() ? conDefault.group(1) : valor);
    }

    @Test
    void laCarpetaDeCloudinarySaleDeSuVariableYPorDefectoEsRomy() throws IOException {
        assertThat(valores()).contains("${CLOUDINARY_CARPETA:romy}");
    }

    @ParameterizedTest
    @ValueSource(strings = {"CLOUDINARY_CLOUD_NAME", "CLOUDINARY_API_KEY", "CLOUDINARY_API_SECRET"})
    void lasCredencialesDeCloudinarySalenDeSusVariables(String variable) throws IOException {
        assertThat(valores()).anyMatch(valor -> valor.startsWith("${" + variable + "}")
                || valor.startsWith("${" + variable + ":"));
    }

    @Test
    void seAceptaUnaListaDeHastaDiezMegas() throws IOException {
        assertThat(tamanio("spring.servlet.multipart.max-file-size")).isEqualTo(DataSize.ofMegabytes(10));
        assertThat(tamanio("spring.servlet.multipart.max-request-size")).isGreaterThanOrEqualTo(DataSize.ofMegabytes(10));
    }
}
