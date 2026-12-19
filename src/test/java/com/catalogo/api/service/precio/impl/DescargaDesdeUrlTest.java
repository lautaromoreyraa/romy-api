package com.catalogo.api.service.precio.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.catalogo.api.exception.PlanillaDePreciosException;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

class DescargaDesdeUrlTest {

    private static final String INICIO = "https://8.8.8.8/lista";
    private final HttpClient cliente = mock(HttpClient.class);
    private final DescargaDePlanillaServiceImpl descarga = new DescargaDePlanillaServiceImpl();
    private final List<String> pedidos = new ArrayList<>();

    @BeforeEach
    void preparar() {
        ReflectionTestUtils.setField(descarga, "cliente", cliente);
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://127.0.0.1/lista", "https://[::1]/lista", "http://8.8.8.8/lista"})
    void rechazaAntesDeDescargarSinRevelarLaUrl(String url) {
        assertThatThrownBy(() -> descarga.descargar(url)).isInstanceOf(PlanillaDePreciosException.class)
                .hasMessageNotContaining(url);
        verifyNoInteractions(cliente);
    }

    @Test
    void elClienteNoSigueRedireccionesAutomaticas() {
        var real = (HttpClient) ReflectionTestUtils.getField(new DescargaDePlanillaServiceImpl(), "cliente");
        assertThat(real.followRedirects()).isEqualTo(HttpClient.Redirect.NEVER);
    }

    @Test
    void aceptaTresRedireccionesPublicas() {
        responder("/uno", "/dos", "https://1.1.1.1/tres");
        assertThat(descarga.descargar(INICIO)).isEqualTo("csv");
        assertThat(pedidos).containsExactly(INICIO, "https://8.8.8.8/uno", "https://8.8.8.8/dos", "https://1.1.1.1/tres");
    }

    @Test
    void cortaAntesDelCuartoDestino() {
        responder("/uno", "/dos", "/tres", "/cuatro");
        assertThatThrownBy(() -> descarga.descargar(INICIO)).isInstanceOf(PlanillaDePreciosException.class);
        assertThat(pedidos).hasSize(4);
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://10.0.0.1/lista", "http://1.1.1.1/lista", "https://[fc00::1]/lista"})
    void vuelveAValidarCadaDestinoAntesDePedirlo(String destino) {
        responder("/uno", destino);
        assertThatThrownBy(() -> descarga.descargar(INICIO)).isInstanceOf(PlanillaDePreciosException.class)
                .hasMessageNotContaining(destino);
        assertThat(pedidos).containsExactly(INICIO, "https://8.8.8.8/uno");
    }

    @SuppressWarnings("unchecked")
    private void responder(String... destinos) {
        when(cliente.<InputStream>sendAsync(any(), any())).thenAnswer(invocacion -> {
            HttpRequest pedido = invocacion.getArgument(0);
            int indice = pedidos.size();
            pedidos.add(pedido.uri().toString());
            HttpResponse<InputStream> respuesta = mock(HttpResponse.class);
            when(respuesta.uri()).thenReturn(pedido.uri());
            when(respuesta.body()).thenReturn(new ByteArrayInputStream("csv".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            when(respuesta.statusCode()).thenReturn(indice < destinos.length ? 307 : 200);
            Map<String, List<String>> cabeceras = indice < destinos.length
                    ? Map.of("Location", List.of(destinos[indice])) : Map.of();
            when(respuesta.headers()).thenReturn(HttpHeaders.of(cabeceras, (nombre, valor) -> true));
            return CompletableFuture.completedFuture(respuesta);
        });
    }
}
