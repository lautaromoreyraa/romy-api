package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TurnstileUtilTest {

    @Test
    void apruebaCuandoCloudflareRespondeSuccessTrue() {
        assertThat(TurnstileUtil.aprobado("""
                {"success": true, "error-codes": [], "hostname": "administracion.example.com"}""")).isTrue();
        assertThat(TurnstileUtil.aprobado("{\"success\":true}")).isTrue();
    }

    @Test
    void rechazaCuandoCloudflareRespondeSuccessFalse() {
        assertThat(TurnstileUtil.aprobado("""
                {"success": false, "error-codes": ["invalid-input-response"]}""")).isFalse();
    }

    @Test
    void rechazaUnaRespuestaVaciaNulaOQueNoEsDeSiteverify() {
        assertThat(TurnstileUtil.aprobado(null)).isFalse();
        assertThat(TurnstileUtil.aprobado("")).isFalse();
        assertThat(TurnstileUtil.aprobado("<html>Bad Gateway</html>")).isFalse();
        assertThat(TurnstileUtil.aprobado("{\"success\": trueish}")).isFalse();
    }
}
