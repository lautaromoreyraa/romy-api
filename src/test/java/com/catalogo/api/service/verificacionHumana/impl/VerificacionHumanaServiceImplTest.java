package com.catalogo.api.service.verificacionHumana.impl;

import static com.catalogo.api.fixture.RespuestasDeTurnstile.CON_CLAVE_DE_PRUEBA;
import static com.catalogo.api.fixture.RespuestasDeTurnstile.FALLIDA_CON_CLAVE_DE_PRUEBA;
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
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class VerificacionHumanaServiceImplTest {

    @Mock
    private HttpClient cliente;

    @Mock
    private HttpResponse<String> respuesta;

    private VerificacionHumanaServiceImpl conSiteverify(String host, String accion, String... perfiles)
            throws IOException, InterruptedException {
        return conRespuesta("""
                {"success":true,"hostname":"%s","action":"%s"}
                """.formatted(host, accion), perfiles);
    }

    private VerificacionHumanaServiceImpl conRespuesta(String cuerpo, String... perfiles)
            throws IOException, InterruptedException {
        var entorno = new MockEnvironment();
        entorno.setActiveProfiles(perfiles);
        VerificacionHumanaServiceImpl servicio = new VerificacionHumanaServiceImpl(
                "secreto", " romy.com.ar , Admin.Romy.com.ar ,", entorno);
        ReflectionTestUtils.setField(servicio, "cliente", cliente);
        when(cliente.<String>send(any(), any())).thenReturn(respuesta);
        when(respuesta.body()).thenReturn(cuerpo);
        return servicio;
    }

    @ParameterizedTest
    @ValueSource(strings = {"login", "pedido"})
    void enDevAceptaLaClaveDePruebaSinAccionYConElHostDeEjemplo(String accion) throws Exception {
        conRespuesta(CON_CLAVE_DE_PRUEBA, "dev").verificar("token", "203.0.113.7", accion);
    }

    @ParameterizedTest
    @ValueSource(strings = {"login", "pedido"})
    void rechazaLaClaveDePruebaEnProdConOSinDevYSinPerfil(String accion) throws Exception {
        for (String[] perfiles : new String[][] {{"prod"}, {"dev", "prod"}, {}}) {
            var servicio = conRespuesta(CON_CLAVE_DE_PRUEBA, perfiles);
            assertThatThrownBy(() -> servicio.verificar("token", "203.0.113.7", accion))
                    .as("Perfiles activos [%s]", String.join(", ", perfiles))
                    .isInstanceOf(VerificacionHumanaException.class);
        }
    }

    @Test
    void enDevRechazaLaClaveDePruebaSiCloudflareIndicaQueFallo() throws Exception {
        var servicio = conRespuesta(FALLIDA_CON_CLAVE_DE_PRUEBA, "dev");

        assertThatThrownBy(() -> servicio.verificar("token", "203.0.113.7", "login"))
                .isInstanceOf(VerificacionHumanaException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"login", "pedido"})
    void aceptaElHostConfiguradoConEspaciosYMayusculasSiCoincideLaAccion(String accion) throws Exception {
        conSiteverify("admin.romy.com.ar", accion).verificar("token", "203.0.113.7", accion);
    }

    @ParameterizedTest
    @ValueSource(strings = {"dev", "prod", "default"})
    void sinMarcaDePruebaRechazaOtroHostAunqueCoincidaLaAccion(String perfil) throws Exception {
        var servicio = conSiteverify("otro.com", "login", perfil);

        assertThatThrownBy(() -> servicio.verificar("token", "203.0.113.7", "login"))
                .isInstanceOf(VerificacionHumanaException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"dev", "prod", "default"})
    void sinMarcaDePruebaRechazaOtraAccionAunqueElHostEstePermitido(String perfil) throws Exception {
        var servicio = conSiteverify("admin.romy.com.ar", "login", perfil);

        assertThatThrownBy(() -> servicio.verificar("token", "203.0.113.7", "pedido"))
                .isInstanceOf(VerificacionHumanaException.class);
    }
}
