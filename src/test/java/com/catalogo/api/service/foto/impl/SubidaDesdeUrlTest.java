package com.catalogo.api.service.foto.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.catalogo.api.util.CloudinaryUtil;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Flow;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

class SubidaDesdeUrlTest {

    private final HttpClient cliente = mock(HttpClient.class);
    private final SubidaACloudinaryServiceImpl servicio = new SubidaACloudinaryServiceImpl(
            "nube", "clave", "ficticio", "romy/fotos", Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));

    @BeforeEach
    void preparar() {
        ReflectionTestUtils.setField(servicio, "cliente", cliente);
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://localhost/a.jpg", "https://192.168.1.2/a.jpg", "https://[::1]/a.jpg"})
    void impideEnviarFotosDeRedesInternasACloudinary(String url) {
        assertThatThrownBy(() -> servicio.subirDesdeUrl(url, "producto-1"))
                .isInstanceOf(RuntimeException.class).hasMessageNotContaining(url);
        verifyNoInteractions(cliente);
    }

    @Test
    @SuppressWarnings("unchecked")
    void firmaYEnviaLosFormatosPermitidosAlSubirDesdeUrl() throws Exception {
        HttpResponse<String> respuesta = mock(HttpResponse.class);
        when(respuesta.statusCode()).thenReturn(200);
        when(respuesta.body()).thenReturn("{\"secure_url\":\"https://res.cloudinary.com/nube/image/upload/v1/a.jpg\"}");
        var captura = org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
        when(cliente.<String>send(captura.capture(), any())).thenReturn(respuesta);

        servicio.subirDesdeUrl("https://8.8.8.8/a.jpg", "producto-1");

        var cuerpo = HttpResponse.BodySubscribers.ofString(StandardCharsets.UTF_8);
        captura.getValue().bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<ByteBuffer>() {
            public void onSubscribe(Flow.Subscription suscripcion) { cuerpo.onSubscribe(suscripcion); }
            public void onNext(ByteBuffer datos) { cuerpo.onNext(List.of(datos)); }
            public void onError(Throwable error) { cuerpo.onError(error); }
            public void onComplete() { cuerpo.onComplete(); }
        });
        var formulario = Arrays.stream(cuerpo.getBody().toCompletableFuture().join().split("&"))
                .map(par -> par.split("=", 2))
                .collect(Collectors.toMap(par -> par[0], par -> URLDecoder.decode(par[1], StandardCharsets.UTF_8)));
        var firmados = Map.of("allowed_formats", "jpg,jpeg,png,webp", "folder", "romy/fotos",
                "overwrite", "false", "public_id", "producto-1", "timestamp", "0");
        assertThat(formulario).containsAllEntriesOf(firmados)
                .containsEntry("signature", CloudinaryUtil.firmar(firmados, "ficticio"));
    }
}
