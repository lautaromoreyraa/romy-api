package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.domain.LineaDePedido;
import com.catalogo.api.domain.Pedido;
import com.catalogo.api.enumeration.EstadoDePedido;
import com.catalogo.api.enumeration.FormaDeEntrega;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MensajeDeTelegramUtilTest {

    private static final String PANEL = "https://panel.romy.com.ar";
    private static final String TELEFONO = "5493624123456";
    private static final String DIRECCION = "Av. Siempre Viva 742";
    private static final String NOTA = "Tocar timbre dos veces";

    private static Pedido pedido(FormaDeEntrega forma) {
        Pedido pedido = Pedido.builder()
                .numero(123L)
                .idPublico("0f8fad5b-d9cb-469f-a165-70867728950e")
                .nombreDelCliente("Ana Pérez")
                .telefono(TELEFONO)
                .formaDeEntrega(forma)
                .direccion(forma == FormaDeEntrega.ENVIO ? DIRECCION : null)
                .nota(NOTA)
                .estado(EstadoDePedido.NUEVO)
                .costoDeEnvio(forma == FormaDeEntrega.ENVIO ? new BigDecimal("1500.00") : BigDecimal.ZERO)
                .build();
        pedido.agregarLinea(LineaDePedido.builder().id(1L).productoId(10L).nombre("Cuaderno (Tapa dura)")
                .precioUnitario(new BigDecimal("2000.00")).cantidad(1).build());
        pedido.agregarLinea(LineaDePedido.builder().id(2L).productoId(11L).nombre("Lápiz")
                .precioUnitario(new BigDecimal("250.25")).cantidad(2).build());
        pedido.setTotal(forma == FormaDeEntrega.ENVIO ? new BigDecimal("4000.50") : new BigDecimal("2500.50"));
        return pedido;
    }

    private static void noLlevaDatosDelCliente(String mensaje) {
        assertThat(mensaje)
                .doesNotContain(TELEFONO)
                .doesNotContain("3624123456")
                .doesNotContain("4123456")
                .doesNotContain(DIRECCION)
                .doesNotContain("Siempre Viva")
                .doesNotContain(NOTA)
                .doesNotContain("timbre");
    }

    @Test
    void elAvisoDePedidoNuevoLlevaNumeroNombreYEnlaceAlPanel() {
        String mensaje = MensajeDeTelegramUtil.pedidoNuevo(pedido(FormaDeEntrega.RETIRO), PANEL);

        assertThat(mensaje)
                .contains("#123")
                .contains("Ana Pérez")
                .contains(PANEL + "/admin/pedidos/123");
    }

    @Test
    void elAvisoDePedidoNuevoLlevaCadaLineaConCantidadNombreYSubtotal() {
        String mensaje = MensajeDeTelegramUtil.pedidoNuevo(pedido(FormaDeEntrega.RETIRO), PANEL);

        assertThat(mensaje)
                .contains("1 × Cuaderno (Tapa dura) — $ 2.000")
                .contains("2 × Lápiz — $ 500,50");
    }

    @Test
    void elAvisoDePedidoNuevoLlevaElTotalSinDecimalesCuandoSonCero() {
        Pedido pedido = pedido(FormaDeEntrega.RETIRO);
        pedido.setTotal(new BigDecimal("2500.00"));

        assertThat(MensajeDeTelegramUtil.pedidoNuevo(pedido, PANEL)).contains("$ 2.500").doesNotContain("$ 2.500,");
    }

    @Test
    void elAvisoDePedidoNuevoLlevaElTotalConDecimalesCuandoLosHay() {
        assertThat(MensajeDeTelegramUtil.pedidoNuevo(pedido(FormaDeEntrega.ENVIO), PANEL)).contains("$ 4.000,50");
    }

    @Test
    void conRetiroElAvisoDiceRetiroEnElLocal() {
        assertThat(MensajeDeTelegramUtil.pedidoNuevo(pedido(FormaDeEntrega.RETIRO), PANEL))
                .contains("Entrega: retiro en el local");
    }

    @Test
    void conEnvioElAvisoDiceEnvio() {
        assertThat(MensajeDeTelegramUtil.pedidoNuevo(pedido(FormaDeEntrega.ENVIO), PANEL))
                .contains("Entrega: envío");
    }

    @Test
    void elAvisoDePedidoNuevoNuncaLlevaTelefonoDireccionNiNota() {
        noLlevaDatosDelCliente(MensajeDeTelegramUtil.pedidoNuevo(pedido(FormaDeEntrega.ENVIO), PANEL));
        noLlevaDatosDelCliente(MensajeDeTelegramUtil.pedidoNuevo(pedido(FormaDeEntrega.RETIRO), PANEL));
    }

    @Test
    void elAvisoDePedidoPagadoDiceQueElPedidoEstaPagadoYEnlazaAlPanel() {
        String mensaje = MensajeDeTelegramUtil.pedidoPagado(pedido(FormaDeEntrega.ENVIO), PANEL);

        assertThat(mensaje)
                .contains("Pedido #123 pagado")
                .contains(PANEL + "/admin/pedidos/123");
    }

    @Test
    void elAvisoDePedidoPagadoNuncaLlevaTelefonoDireccionNiNota() {
        noLlevaDatosDelCliente(MensajeDeTelegramUtil.pedidoPagado(pedido(FormaDeEntrega.ENVIO), PANEL));
    }

    @Test
    void elAvisoDePagoQueNoCoincideLlevaElIdDelPagoYElNumeroDelPedido() {
        String mensaje = MensajeDeTelegramUtil.pagoQueNoCoincide("987654321", 123L);

        assertThat(mensaje).contains("987654321").contains("#123");
    }

    @Test
    void unPagoQueNoCoincideSinPedidoDiceQueNoTienePedidoAsociadoYNoLlevaEnlace() {
        String mensaje = MensajeDeTelegramUtil.pagoQueNoCoincide("987654321", null);

        assertThat(mensaje)
                .contains("987654321")
                .contains("sin pedido asociado")
                .doesNotContain("null")
                .doesNotContain("/admin/pedidos");
    }
}
