package com.catalogo.api.service.verificacionHumana.impl;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.catalogo.api.exception.VerificacionHumanaException;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class VerificacionHumanaServiceImplTest {

    @Mock
    private HttpClient cliente;

    @Mock
    private HttpResponse<String> respuesta;

    private VerificacionHumanaServiceImpl conSiteverify(String host, String accion)
            throws IOException, InterruptedException {
        VerificacionHumanaServiceImpl servicio = new VerificacionHumanaServiceImpl(
                "secreto", " romy.com.ar , Admin.Romy.com.ar ,");
        ReflectionTestUtils.setField(servicio, "cliente", cliente);
        when(cliente.<String>send(any(), any())).thenReturn(respuesta);
        when(respuesta.body()).thenReturn("""
                {"success":true,"hostname":"%s","action":"%s"}
                """.formatted(host, accion));
        return servicio;
    }

    @ParameterizedTest
    @ValueSource(strings = {"login", "pedido"})
    void aceptaElHostConfiguradoConEspaciosYMayusculasSiCoincideLaAccion(String accion) throws Exception {
        conSiteverify("admin.romy.com.ar", accion).verificar("token", "203.0.113.7", accion);
    }

    @Test
    void rechazaOtroHostAunqueCoincidaLaAccion() throws Exception {
        var servicio = conSiteverify("otro.com", "login");

        assertThatThrownBy(() -> servicio.verificar("token", "203.0.113.7", "login"))
                .isInstanceOf(VerificacionHumanaException.class);
    }

    @Test
    void rechazaUnaAccionDistintaDeLaPedidaAunqueElHostEstePermitido() throws Exception {
        var servicio = conSiteverify("admin.romy.com.ar", "login");

        assertThatThrownBy(() -> servicio.verificar("token", "203.0.113.7", "pedido"))
                .isInstanceOf(VerificacionHumanaException.class);
    }
}
