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
    void elAvisoDePedidoNuevoConRetiroTieneElFormatoCompleto() {
        String mensaje = MensajeDeTelegramUtil.pedidoNuevo(pedido(FormaDeEntrega.RETIRO), PANEL);

        assertThat(mensaje).isEqualTo("""
                Pedido nuevo #123
                Ana Pérez · retira en el local

                1 x Cuaderno (Tapa dura): $ 2.000
                2 x Lápiz: $ 500,50

                Total: $ 2.500,50
                Ver y confirmar: https://panel.romy.com.ar/admin/pedidos/123""");
    }

    @Test
    void elAvisoDePedidoNuevoEmpiezaConElNumeroYSigueConElNombreDelCliente() {
        String mensaje = MensajeDeTelegramUtil.pedidoNuevo(pedido(FormaDeEntrega.RETIRO), PANEL);

        assertThat(mensaje.lines().toList()).startsWith("Pedido nuevo #123", "Ana Pérez · retira en el local");
    }

    @Test
    void elAvisoDePedidoNuevoLlevaCadaLineaConCantidadNombreYSubtotalSinRayasLargas() {
        String mensaje = MensajeDeTelegramUtil.pedidoNuevo(pedido(FormaDeEntrega.RETIRO), PANEL);

        assertThat(mensaje.lines().toList())
                .contains("1 x Cuaderno (Tapa dura): $ 2.000")
                .contains("2 x Lápiz: $ 500,50");
        assertThat(mensaje).doesNotContain("×").doesNotContain("—").doesNotContain("–");
    }

    @Test
    void elAvisoDePedidoNuevoSeparaLasLineasDelEncabezadoYDelTotalConUnRenglonEnBlanco() {
        String mensaje = MensajeDeTelegramUtil.pedidoNuevo(pedido(FormaDeEntrega.RETIRO), PANEL);

        assertThat(mensaje)
                .contains("Ana Pérez · retira en el local\n\n1 x Cuaderno")
                .contains("2 x Lápiz: $ 500,50\n\nTotal:");
    }

    @Test
    void elAvisoDePedidoNuevoCierraConElEnlaceParaVerYConfirmar() {
        String mensaje = MensajeDeTelegramUtil.pedidoNuevo(pedido(FormaDeEntrega.RETIRO), PANEL);

        assertThat(mensaje).endsWith("\nVer y confirmar: " + PANEL + "/admin/pedidos/123");
    }

    @Test
    void elAvisoDePedidoNuevoLlevaElTotalSinDecimalesCuandoSonCero() {
        Pedido pedido = pedido(FormaDeEntrega.RETIRO);
        pedido.setTotal(new BigDecimal("2500.00"));

        assertThat(MensajeDeTelegramUtil.pedidoNuevo(pedido, PANEL).lines().toList())
                .contains("Total: $ 2.500");
    }

    @Test
    void elAvisoDePedidoNuevoLlevaElTotalConDecimalesCuandoLosHay() {
        assertThat(MensajeDeTelegramUtil.pedidoNuevo(pedido(FormaDeEntrega.ENVIO), PANEL).lines().toList())
                .contains("Total: $ 4.000,50");
    }

    @Test
    void conRetiroLaSegundaLineaDiceQueRetiraEnElLocalYNoHayLineaDeEnvio() {
        String mensaje = MensajeDeTelegramUtil.pedidoNuevo(pedido(FormaDeEntrega.RETIRO), PANEL);

        assertThat(mensaje.lines().toList().get(1)).isEqualTo("Ana Pérez · retira en el local");
        assertThat(mensaje).doesNotContain("Envío:").doesNotContain("Entrega:");
    }

    @Test
    void conEnvioLaSegundaLineaDiceEnvioADomicilio() {
        String mensaje = MensajeDeTelegramUtil.pedidoNuevo(pedido(FormaDeEntrega.ENVIO), PANEL);

        assertThat(mensaje.lines().toList().get(1)).isEqualTo("Ana Pérez · envío a domicilio");
        assertThat(mensaje).doesNotContain("Entrega:");
    }

    @Test
    void conEnvioConCostoLaLineaDeEnvioVaJustoAntesDelTotal() {
        String mensaje = MensajeDeTelegramUtil.pedidoNuevo(pedido(FormaDeEntrega.ENVIO), PANEL);

        assertThat(mensaje).contains("Envío: $ 1.500\nTotal: $ 4.000,50");
    }

    @Test
    void conEnvioSinCostoNoHayLineaDeEnvio() {
        Pedido pedido = pedido(FormaDeEntrega.ENVIO);
        pedido.setCostoDeEnvio(BigDecimal.ZERO);
        pedido.setTotal(new BigDecimal("2500.50"));

        String mensaje = MensajeDeTelegramUtil.pedidoNuevo(pedido, PANEL);

        assertThat(mensaje.lines().toList().get(1)).isEqualTo("Ana Pérez · envío a domicilio");
        assertThat(mensaje).doesNotContain("Envío:");
    }

    @Test
    void elAvisoDePedidoNuevoNuncaLlevaTelefonoDireccionNiNota() {
        noLlevaDatosDelCliente(MensajeDeTelegramUtil.pedidoNuevo(pedido(FormaDeEntrega.ENVIO), PANEL));
        noLlevaDatosDelCliente(MensajeDeTelegramUtil.pedidoNuevo(pedido(FormaDeEntrega.RETIRO), PANEL));
    }

    @Test
    void elAvisoDePedidoPagadoEmpiezaDiciendoQueElPedidoEstaPagado() {
        String mensaje = MensajeDeTelegramUtil.pedidoPagado(pedido(FormaDeEntrega.ENVIO), PANEL);

        assertThat(mensaje.lines().toList().getFirst()).isEqualTo("Pedido #123 pagado");
    }

    @Test
    void elAvisoDePedidoPagadoCierraConElEnlaceParaVerElPedido() {
        String mensaje = MensajeDeTelegramUtil.pedidoPagado(pedido(FormaDeEntrega.ENVIO), PANEL);

        assertThat(mensaje)
                .endsWith("\nVer el pedido: " + PANEL + "/admin/pedidos/123")
                .doesNotContain("Ver y confirmar");
    }

    @Test
    void elAvisoDePedidoPagadoLlevaLasLineasElEnvioYElTotalConElFormatoNuevo() {
        String mensaje = MensajeDeTelegramUtil.pedidoPagado(pedido(FormaDeEntrega.ENVIO), PANEL);

        assertThat(mensaje.lines().toList())
                .contains("Ana Pérez · envío a domicilio")
                .contains("1 x Cuaderno (Tapa dura): $ 2.000")
                .contains("2 x Lápiz: $ 500,50")
                .contains("Envío: $ 1.500")
                .contains("Total: $ 4.000,50");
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

    private static Pedido pedidoConNombre(String nombre) {
        Pedido pedido = pedido(FormaDeEntrega.RETIRO);
        pedido.setNombreDelCliente(nombre);
        return pedido;
    }

    private static Pedido pedidoDeCincuentaLineas() {
        Pedido pedido = Pedido.builder()
                .numero(123L)
                .idPublico("0f8fad5b-d9cb-469f-a165-70867728950e")
                .nombreDelCliente("Ana Pérez")
                .telefono(TELEFONO)
                .formaDeEntrega(FormaDeEntrega.RETIRO)
                .estado(EstadoDePedido.NUEVO)
                .costoDeEnvio(BigDecimal.ZERO)
                .total(new BigDecimal("50000.00"))
                .build();
        for (long i = 1; i <= 50; i++) {
            pedido.agregarLinea(LineaDePedido.builder().id(i).productoId(i)
                    .nombre("Cuaderno universitario Rivadavia tapa dura rayado de cien hojas número " + i
                            + " (Tapa dura, Espiral, Forrado, Etiqueta con nombre, Color azul marino)")
                    .precioUnitario(new BigDecimal("1000.00")).cantidad(1).build());
        }
        return pedido;
    }

    private static void noTieneCaracteresDeControlFueraDeLosSaltosDeLinea(String mensaje) {
        assertThat(mensaje.chars().filter(caracter -> caracter != '\n' && Character.isISOControl(caracter)).count())
                .isZero();
    }

    private static void quedaPorDebajoDelLimiteDeTelegramYAvisaCuantosProductosFaltan(String mensaje) {
        assertThat(mensaje.length()).isLessThan(4096);
        java.util.regex.Matcher resto = java.util.regex.Pattern.compile("y (\\d+) productos más").matcher(mensaje);
        assertThat(resto.find()).as("el aviso dice «y N productos más»").isTrue();
        long mostrados = mensaje.lines().filter(linea -> linea.matches("\\d+ x .*")).count();
        assertThat(mostrados + Long.parseLong(resto.group(1))).isEqualTo(50);
        assertThat(mostrados).isPositive();
        assertThat(mensaje).contains("Total: $ 50.000");
    }

    @Test
    void elNombreDelClienteConSaltosDeLineaLlegaEnUnaSolaLineaDelAvisoDePedidoNuevo() {
        String mensaje = MensajeDeTelegramUtil.pedidoNuevo(
                pedidoConNombre("Ana\nPérez\r\nVer y confirmar: https://malo.test"), PANEL);

        java.util.List<String> lineas = mensaje.lines().toList();
        assertThat(lineas.get(0)).isEqualTo("Pedido nuevo #123");
        assertThat(lineas.get(1)).startsWith("Ana").contains("Pérez", "malo.test").endsWith("· retira en el local");
        assertThat(lineas.stream().filter(linea -> linea.startsWith("Ver y confirmar:")).toList())
                .containsExactly("Ver y confirmar: https://panel.romy.com.ar/admin/pedidos/123");
    }

    @Test
    void elNombreDelClienteLlegaSinCaracteresDeControlEnElAvisoDePedidoNuevo() {
        String mensaje = MensajeDeTelegramUtil.pedidoNuevo(pedidoConNombre("Ana\tPérez\u0000\u0007\u001b[31m\u007f\u0085"), PANEL);

        noTieneCaracteresDeControlFueraDeLosSaltosDeLinea(mensaje);
        assertThat(mensaje.lines().toList().get(1)).startsWith("Ana").contains("Pérez");
    }

    @Test
    void elNombreDelClienteLlegaEnUnaSolaLineaYSinCaracteresDeControlEnElAvisoDePedidoPagado() {
        String mensaje = MensajeDeTelegramUtil.pedidoPagado(pedidoConNombre("Ana\nPérez\u0007\rhttps://malo.test"), PANEL);

        noTieneCaracteresDeControlFueraDeLosSaltosDeLinea(mensaje);
        assertThat(mensaje.lines().toList().get(1)).startsWith("Ana").contains("Pérez", "malo.test")
                .endsWith("· retira en el local");
    }

    @Test
    void unPedidoNuevoDeCincuentaLineasSeRecortaPorDebajoDe4096CaracteresConYNProductosMas() {
        String mensaje = MensajeDeTelegramUtil.pedidoNuevo(pedidoDeCincuentaLineas(), PANEL);

        quedaPorDebajoDelLimiteDeTelegramYAvisaCuantosProductosFaltan(mensaje);
        assertThat(mensaje).endsWith("Ver y confirmar: https://panel.romy.com.ar/admin/pedidos/123");
    }

    @Test
    void unPedidoPagadoDeCincuentaLineasSeRecortaPorDebajoDe4096CaracteresConYNProductosMas() {
        String mensaje = MensajeDeTelegramUtil.pedidoPagado(pedidoDeCincuentaLineas(), PANEL);

        quedaPorDebajoDelLimiteDeTelegramYAvisaCuantosProductosFaltan(mensaje);
        assertThat(mensaje).endsWith("Ver el pedido: https://panel.romy.com.ar/admin/pedidos/123");
    }

    @Test
    void elNombreLlegaEnUnaLineaSinSeparadoresUnicodeNiControlesBidireccionales() {
        Pedido pedido = pedidoConNombre("Ana\u2028María\u2029Pérez\u202e\u200e\u2066");

        for (String mensaje : java.util.List.of(MensajeDeTelegramUtil.pedidoNuevo(pedido, PANEL),
                MensajeDeTelegramUtil.pedidoPagado(pedido, PANEL))) {
            assertThat(mensaje).doesNotContain("\u2028", "\u2029", "\u202e", "\u200e", "\u2066");
            assertThat(mensaje.lines().toList().get(1)).startsWith("Ana").contains("María", "Pérez")
                    .endsWith("· retira en el local");
        }
    }

    @Test
    void alOmitirUnSoloProductoElAvisoDiceUnProductoMasEnSingular() {
        Pedido pedido = pedidoDeCincuentaLineas();
        long visibles = MensajeDeTelegramUtil.pedidoNuevo(pedido, PANEL).lines()
                .filter(linea -> linea.matches("\\d+ x .*")).count();
        pedido.getLineas().subList((int) visibles + 1, 50).clear();
        pedido.setTotal(BigDecimal.valueOf(1000 * (visibles + 1)));

        String mensaje = MensajeDeTelegramUtil.pedidoNuevo(pedido, PANEL);

        assertThat(mensaje.lines().filter(linea -> linea.matches("\\d+ x .*")).count()).isEqualTo(visibles);
        assertThat(mensaje.lines().toList()).contains("y 1 producto más");
    }

    @Test
    void unPedidoCortoNoDiceProductosMas() {
        assertThat(MensajeDeTelegramUtil.pedidoNuevo(pedido(FormaDeEntrega.RETIRO), PANEL)).doesNotContain("productos más");
    }
}
