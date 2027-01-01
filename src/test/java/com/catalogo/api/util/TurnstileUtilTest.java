package com.catalogo.api.util;

import static com.catalogo.api.fixture.RespuestasDeTurnstile.CON_CLAVE_DE_PRUEBA;
import static com.catalogo.api.fixture.RespuestasDeTurnstile.FALLIDA_CON_CLAVE_DE_PRUEBA;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class TurnstileUtilTest {

    private static final List<String> HOSTNAMES = List.of("romy.com.ar", "administracion.romy.com.ar");

    @Test
    void apruebaLaRespuestaDeLaClaveDePruebaSinAccion() {
        assertThat(TurnstileUtil.aprobadoConClaveDePrueba(CON_CLAVE_DE_PRUEBA)).isTrue();
    }

    @Test
    void rechazaLaClaveDePruebaCuandoSuccessEsFalso() {
        assertThat(TurnstileUtil.aprobadoConClaveDePrueba(FALLIDA_CON_CLAVE_DE_PRUEBA)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"success\":true}",
            "{\"success\":true,\"metadata\":{}}",
            "{\"success\":true,\"metadata\":{\"result_with_testing_key\":false}}"
    })
    void rechazaComoPruebaUnaRespuestaExitosaSinMarcaOConMarcaFalsa(String cuerpo) {
        assertThat(TurnstileUtil.aprobadoConClaveDePrueba(cuerpo)).isFalse();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "<html>Bad Gateway</html>")
    void rechazaComoPruebaUnaRespuestaNulaVaciaOEnHtml(String cuerpo) {
        assertThat(TurnstileUtil.aprobadoConClaveDePrueba(cuerpo)).isFalse();
    }

    private static String respuesta(boolean success, String hostname, String accion) {
        return """
                {"success": %s, "error-codes": [], "challenge_ts": "2026-12-18T12:00:00.000Z", "hostname": "%s", "action": "%s"}"""
                .formatted(success, hostname, accion);
    }

    @Test
    void apruebaConSuccessTrueUnHostnameConfiguradoYLaAccionPedida() {
        assertThat(TurnstileUtil.aprobado(respuesta(true, "romy.com.ar", "pedido"), HOSTNAMES, "pedido")).isTrue();
        assertThat(TurnstileUtil.aprobado(respuesta(true, "administracion.romy.com.ar", "login"), HOSTNAMES, "login"))
                .isTrue();
    }

    @Test
    void apruebaSinEspaciosEntreLosCamposDelJson() {
        String compacta = "{\"success\":true,\"hostname\":\"romy.com.ar\",\"action\":\"pedido\"}";

        assertThat(TurnstileUtil.aprobado(compacta, HOSTNAMES, "pedido")).isTrue();
    }

    @Test
    void rechazaCuandoCloudflareRespondeSuccessFalseAunqueHostnameYAccionCoincidan() {
        assertThat(TurnstileUtil.aprobado(respuesta(false, "romy.com.ar", "pedido"), HOSTNAMES, "pedido")).isFalse();
    }

    @Test
    void rechazaUnTokenEmitidoParaUnSitioQueNoEstaConfigurado() {
        assertThat(TurnstileUtil.aprobado(respuesta(true, "otro-sitio.com", "pedido"), HOSTNAMES, "pedido")).isFalse();
    }

    @Test
    void rechazaUnHostnameQueSoloEmpiezaOTerminaComoUnoConfigurado() {
        assertThat(TurnstileUtil.aprobado(respuesta(true, "romy.com.ar.atacante.com", "pedido"), HOSTNAMES, "pedido"))
                .isFalse();
        assertThat(TurnstileUtil.aprobado(respuesta(true, "falso-romy.com.ar", "pedido"), HOSTNAMES, "pedido"))
                .isFalse();
    }

    @Test
    void elHostnameSeComparaSinDistinguirMayusculas() {
        assertThat(TurnstileUtil.aprobado(respuesta(true, "Romy.COM.ar", "pedido"), HOSTNAMES, "pedido")).isTrue();
        assertThat(TurnstileUtil.aprobado(respuesta(true, "romy.com.ar", "pedido"), List.of("ROMY.com.AR"), "pedido"))
                .isTrue();
    }

    @Test
    void rechazaUnTokenDelLoginUsadoParaUnPedido() {
        assertThat(TurnstileUtil.aprobado(respuesta(true, "romy.com.ar", "login"), HOSTNAMES, "pedido")).isFalse();
    }

    @Test
    void rechazaUnTokenDeUnPedidoUsadoParaElLogin() {
        assertThat(TurnstileUtil.aprobado(respuesta(true, "administracion.romy.com.ar", "pedido"), HOSTNAMES, "login"))
                .isFalse();
    }

    @Test
    void rechazaUnaAccionQueSoloEmpiezaComoLaPedida() {
        assertThat(TurnstileUtil.aprobado(respuesta(true, "romy.com.ar", "login-viejo"), HOSTNAMES, "login")).isFalse();
    }

    @Test
    void rechazaUnaRespuestaSinHostnameOSinAccion() {
        assertThat(TurnstileUtil.aprobado("{\"success\":true,\"action\":\"pedido\"}", HOSTNAMES, "pedido")).isFalse();
        assertThat(TurnstileUtil.aprobado("{\"success\":true,\"hostname\":\"romy.com.ar\"}", HOSTNAMES, "pedido"))
                .isFalse();
    }

    @Test
    void sinHostnamesConfiguradosNoApruebaNada() {
        assertThat(TurnstileUtil.aprobado(respuesta(true, "romy.com.ar", "pedido"), List.of(), "pedido")).isFalse();
    }

    @Test
    void rechazaUnaRespuestaVaciaNulaOQueNoEsDeSiteverify() {
        assertThat(TurnstileUtil.aprobado(null, HOSTNAMES, "pedido")).isFalse();
        assertThat(TurnstileUtil.aprobado("", HOSTNAMES, "pedido")).isFalse();
        assertThat(TurnstileUtil.aprobado("<html>Bad Gateway</html>", HOSTNAMES, "pedido")).isFalse();
        assertThat(TurnstileUtil.aprobado(
                "{\"success\": trueish, \"hostname\": \"romy.com.ar\", \"action\": \"pedido\"}", HOSTNAMES, "pedido"))
                .isFalse();
    }
}
