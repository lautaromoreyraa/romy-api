package com.catalogo.api.mapper.businessConfig.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.dto.response.AdminBusinessConfigResponse;
import com.catalogo.api.dto.response.BusinessConfigResponse;
import com.catalogo.api.domain.BusinessConfig;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class BusinessConfigMapperImplTest {

    private final BusinessConfigMapperImpl mapper = new BusinessConfigMapperImpl();

    @Test
    void toResponse_copiesEveryField() {
        BusinessConfig config = BusinessConfig.builder()
                .id(1L)
                .name("Tano")
                .logoUrl("https://res.cloudinary.com/demo/tano-logo.png")
                .whatsappNumber("5493624123456")
                .currency("ARS")
                .direccion("Av. 9 de Julio 1234")
                .localidad("Resistencia")
                .provincia("Chaco")
                .horarios("Lunes a viernes de 8 a 12")
                .preciosActualizadosEn(Instant.parse("2026-12-03T14:00:00Z"))
                .build();

        BusinessConfigResponse response = mapper.toResponse(config);

        assertThat(response).isEqualTo(new BusinessConfigResponse(
                "Tano",
                "https://res.cloudinary.com/demo/tano-logo.png",
                "5493624123456",
                "ARS",
                "Av. 9 de Julio 1234",
                "Resistencia",
                "Chaco",
                "Lunes a viernes de 8 a 12",
                Instant.parse("2026-12-03T14:00:00Z")));
    }

    @Test
    void laRespuestaDelPanelCopiaLosCamposPublicosYElMargen() {
        BusinessConfig config = BusinessConfig.builder()
                .id(1L)
                .name("Tano")
                .logoUrl("https://res.cloudinary.com/demo/tano-logo.png")
                .whatsappNumber("5493624123456")
                .currency("ARS")
                .margenPorcentaje(new BigDecimal("40.00"))
                .direccion("Av. 9 de Julio 1234")
                .localidad("Resistencia")
                .provincia("Chaco")
                .horarios("Lunes a viernes de 8 a 12")
                .preciosActualizadosEn(Instant.parse("2026-12-03T14:00:00Z"))
                .build();

        AdminBusinessConfigResponse response = mapper.toAdminResponse(config);

        assertThat(response).isEqualTo(new AdminBusinessConfigResponse(
                "Tano",
                "https://res.cloudinary.com/demo/tano-logo.png",
                "5493624123456",
                "ARS",
                new BigDecimal("40.00"),
                "Av. 9 de Julio 1234",
                "Resistencia",
                "Chaco",
                "Lunes a viernes de 8 a 12",
                Instant.parse("2026-12-03T14:00:00Z")));
    }

    @Test
    void sinDireccionCargadaLasDosRespuestasLaDevuelvenNula() {
        BusinessConfig config = BusinessConfig.builder()
                .id(1L)
                .name("Tano")
                .whatsappNumber("5493624123456")
                .currency("ARS")
                .build();

        assertThat(mapper.toResponse(config).direccion()).isNull();
        assertThat(mapper.toAdminResponse(config).direccion()).isNull();
        assertThat(mapper.toResponse(config).localidad()).isNull();
        assertThat(mapper.toResponse(config).horarios()).isNull();
        assertThat(mapper.toResponse(config).preciosActualizadosEn()).isNull();
    }

    @Test
    void ambasRespuestasCopianLaMonedaQueEntregaElServicio() {
        var negocio = BusinessConfig.builder().currency("USD").build();
        assertThat(mapper.toResponse(negocio).currency()).isEqualTo("USD");
        assertThat(mapper.toAdminResponse(negocio).currency()).isEqualTo("USD");
    }
}
