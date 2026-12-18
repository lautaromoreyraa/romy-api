package com.catalogo.api.service.foto.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.dto.response.FirmaDeSubidaResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class SubidaACloudinaryServiceImplTest {

    private final SubidaACloudinaryServiceImpl servicio = new SubidaACloudinaryServiceImpl(
            "nube", "clave", "secreto-ficticio", "romy/fotos",
            Clock.fixed(Instant.ofEpochMilli(1700000000987L), ZoneOffset.UTC));

    @Test
    void serializaLosFormatosPermitidosSinExponerElSecreto() {
        JsonMapper mapper = JsonMapper.builder().build();
        String cuerpo = mapper.writeValueAsString(servicio.firmaDeSubida());

        assertThat(cuerpo).doesNotContain("secreto-ficticio");
        assertThat(mapper.readTree(cuerpo).path("formatosPermitidos").asString("")).isEqualTo("jpg,jpeg,png,webp");
    }

    @Test
    void firmaLosFormatosPermitidosLaCarpetaYElInstanteEnSegundosEnOrdenAlfabetico() throws NoSuchAlgorithmException {
        FirmaDeSubidaResponse respuesta = servicio.firmaDeSubida();

        assertThat(respuesta.cloudName()).isEqualTo("nube");
        assertThat(respuesta.apiKey()).isEqualTo("clave");
        assertThat(respuesta.timestamp()).isEqualTo(1700000000L);
        assertThat(respuesta.carpeta()).isEqualTo("romy/fotos");
        String parametros = "allowed_formats=jpg,jpeg,png,webp&folder=romy/fotos&timestamp=1700000000";
        byte[] resumen = MessageDigest.getInstance("SHA-1")
                .digest((parametros + "secreto-ficticio").getBytes(StandardCharsets.UTF_8));
        assertThat(respuesta.firma()).isEqualTo(HexFormat.of().formatHex(resumen));
    }
}
