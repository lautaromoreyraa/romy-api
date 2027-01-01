package com.catalogo.api.mapper.pedido.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.domain.Pedido;
import com.catalogo.api.dto.response.PedidoAdminResponse;
import com.catalogo.api.dto.response.PedidoPublicoResponse;
import com.catalogo.api.enumeration.EstadoDePedido;
import com.catalogo.api.enumeration.FormaDeEntrega;
import com.catalogo.api.mapper.pedido.PedidoMapper;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class PedidoMapperImplTest {

    private final PedidoMapperImpl mapper = new PedidoMapperImpl();

    private static Pedido pedido(FormaDeEntrega forma, String direccion, BigDecimal latitud, BigDecimal longitud) {
        return Pedido.builder()
                .numero(7L)
                .idPublico("0f8fad5b-d9cb-469f-a165-70867728950e")
                .nombreDelCliente("Ana Pérez")
                .telefono("5493624123456")
                .formaDeEntrega(forma)
                .direccion(direccion)
                .latitud(latitud)
                .longitud(longitud)
                .estado(EstadoDePedido.NUEVO)
                .total(new BigDecimal("1000.00"))
                .creadoEn(Instant.parse("2026-12-01T15:00:00Z"))
                .build();
    }

    private static List<String> componentes(Class<? extends Record> tipo) {
        return Arrays.stream(tipo.getRecordComponents()).map(RecordComponent::getName).toList();
    }

    @Test
    void laRespuestaDelPanelLlevaLaLatitudYLaLongitudDelPedido() {
        PedidoAdminResponse respuesta = mapper.toAdminResponse(pedido(FormaDeEntrega.ENVIO, "Av. Sarmiento 1234",
                new BigDecimal("-27.451300"), new BigDecimal("-58.986700")), null);

        assertThat(respuesta.direccion()).isEqualTo("Av. Sarmiento 1234");
        assertThat(respuesta.latitud()).isEqualByComparingTo("-27.4513");
        assertThat(respuesta.longitud()).isEqualByComparingTo("-58.9867");
    }

    @Test
    void unPedidoSinCoordenadasDaLatitudYLongitudNulasEnElPanel() {
        PedidoAdminResponse respuesta = mapper.toAdminResponse(pedido(FormaDeEntrega.RETIRO, null, null, null), null);

        assertThat(respuesta.latitud()).isNull();
        assertThat(respuesta.longitud()).isNull();
    }

    @Test
    void enLaRespuestaDelPanelLaLatitudYLaLongitudVanInmediatamenteDespuesDeLaDireccion() {
        List<String> nombres = componentes(PedidoAdminResponse.class);
        int direccion = nombres.indexOf("direccion");

        assertThat(direccion).isNotNegative();
        assertThat(nombres.subList(direccion, direccion + 3)).containsExactly("direccion", "latitud", "longitud");
    }

    @Test
    void laLatitudYLaLongitudDelPanelSonBigDecimal() {
        assertThat(Arrays.stream(PedidoAdminResponse.class.getRecordComponents())
                .filter(componente -> List.of("latitud", "longitud").contains(componente.getName()))
                .map(RecordComponent::getType))
                .containsExactly(BigDecimal.class, BigDecimal.class);
    }

    @Test
    void laRespuestaPublicaNoTieneCoordenadas() {
        assertThat(componentes(PedidoPublicoResponse.class)).doesNotContain("latitud", "longitud");
    }

    @Test
    void noPermiteMapearUnPedidoSinIndicarElEnlaceDePago() {
        assertThat(PedidoMapper.class.getMethods())
                .noneMatch(m -> (m.getName().equals("toAdminResponse") || m.getName().equals("toPublicoResponse"))
                        && m.getParameterCount() == 1);
    }
}
