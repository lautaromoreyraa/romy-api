package com.catalogo.api.mapper.proveedor.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.domain.Proveedor;
import com.catalogo.api.dto.response.ProveedorResponse;
import org.junit.jupiter.api.Test;

class ProveedorMapperImplTest {

    private final ProveedorMapperImpl mapper = new ProveedorMapperImpl();

    @Test
    void conservaElIdNombreYLasDosUrlsSinIntercambiarlas() {
        var proveedor = Proveedor.builder().id(4L).nombre("Sur")
                .urlDePlanilla("https://sur.test/csv").urlDeFotos("https://sur.test/fotos/").build();

        assertThat(mapper.toResponse(proveedor)).isEqualTo(
                new ProveedorResponse(4L, "Sur", "https://sur.test/csv", "https://sur.test/fotos/"));
    }

    @Test
    void noCompletaLasUrlsAusentesConLasDelPrincipal() {
        var proveedor = Proveedor.builder().id(5L).nombre("Norte").build();

        assertThat(mapper.toResponse(proveedor)).isEqualTo(new ProveedorResponse(5L, "Norte", null, null));
    }
}
