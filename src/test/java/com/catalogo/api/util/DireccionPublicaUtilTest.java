package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetAddress;
import java.net.UnknownHostException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DireccionPublicaUtilTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "0.0.0.0", "127.0.0.1", "127.255.255.254", "10.0.0.1", "172.16.0.1", "172.31.255.254",
            "192.168.0.1", "169.254.1.1", "100.64.0.0", "100.127.255.255", "224.0.0.1", "239.255.255.255",
            "::", "::1", "fc00::1", "fdff::1", "fe80::1", "ff02::1", "::ffff:192.168.0.1"
    })
    void rechazaDireccionesNoPublicas(String ip) throws UnknownHostException {
        assertThat(DireccionPublicaUtil.sonPublicas(InetAddress.getByName(ip))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"8.8.8.8", "100.63.255.254", "100.128.0.1", "172.15.255.254",
            "172.32.0.1", "2606:4700:4700::1111"})
    void aceptaDireccionesPublicasFueraDeLosRangosRestringidos(String ip) throws UnknownHostException {
        assertThat(DireccionPublicaUtil.sonPublicas(InetAddress.getByName(ip))).isTrue();
    }

    @Test
    void rechazaElHostSiCualquieraDeSusDireccionesEsPrivada() throws UnknownHostException {
        var publica = InetAddress.getByName("8.8.8.8");
        var privada = InetAddress.getByName("fd00::1");
        assertThat(DireccionPublicaUtil.sonPublicas(publica, privada)).isFalse();
        assertThat(DireccionPublicaUtil.sonPublicas(privada, publica)).isFalse();
    }
}
