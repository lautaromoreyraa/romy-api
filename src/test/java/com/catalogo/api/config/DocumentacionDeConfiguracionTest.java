package com.catalogo.api.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class DocumentacionDeConfiguracionTest {

    @Test
    void elEjemploDeEntornoIncluyeLocalhostEntreLosHostsDeTurnstile() throws IOException {
        assertThat(Files.readAllLines(Path.of(".env.example")))
                .filteredOn(linea -> linea.startsWith("TURNSTILE_HOSTNAMES="))
                .singleElement().satisfies(linea -> assertThat(Arrays.stream(linea.split("=", 2)[1].split(","))
                        .map(String::strip)).contains("localhost"));
    }

    @Test
    void laTablaDeConfiguracionDocumentaLosHostsDeTurnstile() throws IOException {
        assertThat(Files.readAllLines(Path.of("README.md")))
                .anyMatch(linea -> linea.matches("\\|\\s*`?TURNSTILE_HOSTNAMES`?\\s*\\|.+"));
    }

    @Test
    void elListadoDelPanelIndicaQueLosNuevosYLosPagadosVanPrimero() throws IOException {
        assertThat(Files.readAllLines(Path.of("README.md")))
                .filteredOn(linea -> linea.contains("GET") && linea.contains("`/api/admin/pedidos`"))
                .singleElement().asString()
                .containsIgnoringCase("nuevo")
                .containsIgnoringCase("pagado")
                .containsIgnoringCase("primero");
    }
}
