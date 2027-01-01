package com.catalogo.api.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class DocumentacionDeConfiguracionTest {

    @Test
    void elLoginDelPanelDocumentaElTokenDeTurnstile() throws IOException {
        assertThat(Files.readAllLines(Path.of("README.md")))
                .filteredOn(linea -> linea.contains("POST") && linea.contains("/api/admin/login"))
                .singleElement().asString().contains("username", "password", "turnstileToken");
    }

    @Test
    void elEntornoDeEjemploPermiteUsarElPerfilYElFrontendLocales() throws IOException {
        var entorno = new java.util.Properties();
        try (var archivo = Files.newBufferedReader(Path.of(".env.example"))) {
            entorno.load(archivo);
        }
        assertThat(entorno.getProperty("SPRING_PROFILES_ACTIVE", "dev")).isEqualTo("dev");
        assertThat(entorno.getProperty("APP_CORS_ALLOWED_ORIGINS", "http://localhost:5173").split(","))
                .contains("http://localhost:5173");
    }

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
