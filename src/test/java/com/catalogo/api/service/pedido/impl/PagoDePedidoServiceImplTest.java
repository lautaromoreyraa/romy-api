package com.catalogo.api.service.pedido.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.catalogo.api.domain.PagoDeMercadoPago;
import com.catalogo.api.domain.Pedido;
import com.catalogo.api.enumeration.EstadoDePedido;
import com.catalogo.api.enumeration.FormaDeEntrega;
import com.catalogo.api.exception.FirmaInvalidaException;
import com.catalogo.api.repository.PagoDeMercadoPagoRepository;
import com.catalogo.api.repository.PedidoRepository;
import com.catalogo.api.service.aviso.AvisoService;
import com.catalogo.api.service.mercadoPago.MercadoPagoService;
import com.catalogo.api.service.mercadoPago.PagoConsultado;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionOperations;

class PagoDePedidoServiceImplTest {

    private static final String SECRETO = "secreto-del-webhook";
    private static final String PAGO = "123456789";
    private static final String REQUEST_ID = "req-1";
    private static final Instant AHORA = Instant.parse("2026-12-02T15:00:00Z");
    private static final String TS = String.valueOf(AHORA.toEpochMilli());

    private MercadoPagoService mercadoPago;
    private PagoDeMercadoPagoRepository pagos;
    private PedidoRepository pedidos;
    private AvisoService avisos;
    private PagoDePedidoServiceImpl servicio;
    private Pedido pedido;

    @BeforeEach
    void setUp() {
        mercadoPago = mock(MercadoPagoService.class);
        pagos = mock(PagoDeMercadoPagoRepository.class);
        pedidos = mock(PedidoRepository.class);
        avisos = mock(AvisoService.class);
        servicio = new PagoDePedidoServiceImpl(SECRETO, mercadoPago, pagos, pedidos, avisos, Clock.fixed(AHORA, ZoneOffset.UTC),
                TransactionOperations.withoutTransaction());
        pedido = Pedido.builder()
                .numero(7L)
                .idPublico("id-publico-7")
                .nombreDelCliente("Valentina")
                .telefono("5493624123456")
                .formaDeEntrega(FormaDeEntrega.RETIRO)
                .estado(EstadoDePedido.CONFIRMADO)
                .total(new BigDecimal("15050.00"))
                .build();
        when(pedidos.findConLineasPorIdPublico("id-publico-7")).thenReturn(Optional.of(pedido));
    }

    @Test
    void unAvisoConFirmaInvalidaSeRechazaSinConsultarNada() {
        assertThatThrownBy(() -> servicio.procesarAviso("ts=" + TS + ",v1=abc", REQUEST_ID, PAGO, "payment"))
                .isInstanceOf(FirmaInvalidaException.class);

        verifyNoInteractions(mercadoPago, pagos, avisos);
    }

    @Test
    void rechazaUnAvisoBienFirmadoConMarcaDeTiempoNoNumerica() {
        rechazarMarcaDeTiempo("no-es-un-numero");
    }

    @Test
    void rechazaUnAvisoBienFirmadoDeMasDeDiezMinutos() {
        rechazarMarcaDeTiempo(String.valueOf(AHORA.minusSeconds(601).toEpochMilli()));
    }

    @Test
    void rechazaUnAvisoBienFirmadoDeUnDiaAtras() {
        rechazarMarcaDeTiempo(String.valueOf(AHORA.minusSeconds(86_400).toEpochMilli()));
    }

    private void rechazarMarcaDeTiempo(String ts) {
        String cabecera = firma(PAGO, ts);

        assertThatThrownBy(() -> servicio.procesarAviso(cabecera, REQUEST_ID, PAGO, "payment"))
                .isInstanceOf(FirmaInvalidaException.class);
        verifyNoInteractions(mercadoPago, pagos, avisos);
    }

    @Test
    void aceptaUnAvisoBienFirmadoConMarcaDeTiempoEnSegundosDentroDeLaVentana() {
        String cabecera = firma(PAGO, String.valueOf(AHORA.minusSeconds(300).getEpochSecond()));

        servicio.procesarAviso(cabecera, REQUEST_ID, PAGO, "payment");

        verify(mercadoPago).consultarPago(PAGO);
    }

    @Test
    void rechazaUnAvisoBienFirmadoDeMasDeDiezMinutosEnElFuturo() {
        rechazarMarcaDeTiempo(String.valueOf(AHORA.plusSeconds(601).toEpochMilli()));
    }

    @ParameterizedTest
    @CsvSource({"0, 601, 601", "601, 0, 601", "0, 601, 0", "601, 0, 0"})
    void rechazaDosMarcasDeTiempoEnCualquierOrdenSinConsultarElPago(
            int primeraEnSegundos, int segundaEnSegundos, int firmadaEnSegundos) {
        String firma = firma(PAGO, String.valueOf(AHORA.minusSeconds(firmadaEnSegundos).toEpochMilli()));
        String cabecera = "ts=" + AHORA.minusSeconds(primeraEnSegundos).toEpochMilli()
                + ",ts=" + AHORA.minusSeconds(segundaEnSegundos).toEpochMilli()
                + firma.substring(firma.indexOf(",v1="));

        assertThatThrownBy(() -> servicio.procesarAviso(cabecera, REQUEST_ID, PAGO, "payment"))
                .isInstanceOf(FirmaInvalidaException.class);
        verifyNoInteractions(mercadoPago, pagos, avisos);
    }

    @Test
    void aceptaUnAvisoDeExactamenteDiezMinutos() {
        String cabecera = firma(PAGO, String.valueOf(AHORA.minusSeconds(600).toEpochMilli()));

        servicio.procesarAviso(cabecera, REQUEST_ID, PAGO, "payment");

        verify(mercadoPago).consultarPago(PAGO);
    }

    @Test
    void unAvisoSinFirmaSeRechaza() {
        assertThatThrownBy(() -> servicio.procesarAviso(null, REQUEST_ID, PAGO, "payment"))
                .isInstanceOf(FirmaInvalidaException.class);
    }

    @Test
    void unAvisoQueNoEsDePagoNoHaceNada() {
        servicio.procesarAviso(firma(PAGO), REQUEST_ID, PAGO, "merchant_order");

        verifyNoInteractions(mercadoPago, pagos, avisos);
    }

    @Test
    void unPagoYaRegistradoNoSeVuelveAProcesar() {
        when(pagos.existsByPagoId(PAGO)).thenReturn(true);

        servicio.procesarAviso(firma(PAGO), REQUEST_ID, PAGO, "payment");

        verifyNoInteractions(mercadoPago, avisos);
        verify(pagos, never()).save(any());
    }

    @Test
    void unPagoQueTodaviaNoEstaAprobadoNoSeGuardaParaQueElAvisoSiguienteLoProcese() {
        when(mercadoPago.consultarPago(PAGO)).thenReturn(Optional.of(pago("pending", "ARS", "15050", "id-publico-7")));

        servicio.procesarAviso(firma(PAGO), REQUEST_ID, PAGO, "payment");

        verify(pagos, never()).save(any());
        verifyNoInteractions(avisos);
        assertThat(pedido.getEstado()).isEqualTo(EstadoDePedido.CONFIRMADO);
    }

    @Test
    void unPagoQueMercadoPagoNoEncuentraNoHaceNada() {
        when(mercadoPago.consultarPago(PAGO)).thenReturn(Optional.empty());

        servicio.procesarAviso(firma(PAGO), REQUEST_ID, PAGO, "payment");

        verify(pagos, never()).save(any());
        verifyNoInteractions(avisos);
    }

    @Test
    void unPagoAprobadoQueCoincideMarcaElPedidoPagadoYAvisa() {
        when(mercadoPago.consultarPago(PAGO)).thenReturn(Optional.of(pago("approved", "ARS", "15050", "id-publico-7")));

        servicio.procesarAviso(firma(PAGO), REQUEST_ID, PAGO, "payment");

        assertThat(pedido.getEstado()).isEqualTo(EstadoDePedido.PAGADO);
        assertThat(pedido.getPagadoEn()).isEqualTo(AHORA);
        PagoDeMercadoPago guardado = pagoGuardado();
        assertThat(guardado.getPagoId()).isEqualTo(PAGO);
        assertThat(guardado.getPedidoNumero()).isEqualTo(7L);
        assertThat(guardado.isCoincide()).isTrue();
        verify(avisos).pedidoPagado(pedido);
    }

    @Test
    void unPagoConOtroMontoNoTocaElPedidoYAvisaQueNoCoincide() {
        when(mercadoPago.consultarPago(PAGO)).thenReturn(Optional.of(pago("approved", "ARS", "1", "id-publico-7")));

        servicio.procesarAviso(firma(PAGO), REQUEST_ID, PAGO, "payment");

        assertThat(pedido.getEstado()).isEqualTo(EstadoDePedido.CONFIRMADO);
        assertThat(pagoGuardado().isCoincide()).isFalse();
        verify(avisos).pagoQueNoCoincide(PAGO, 7L);
        verify(avisos, never()).pedidoPagado(any());
    }

    @Test
    void unPagoEnOtraMonedaNoCoincide() {
        when(mercadoPago.consultarPago(PAGO)).thenReturn(Optional.of(pago("approved", "USD", "15050", "id-publico-7")));

        servicio.procesarAviso(firma(PAGO), REQUEST_ID, PAGO, "payment");

        assertThat(pedido.getEstado()).isEqualTo(EstadoDePedido.CONFIRMADO);
        assertThat(pagoGuardado().isCoincide()).isFalse();
        verify(avisos).pagoQueNoCoincide(PAGO, 7L);
    }

    @Test
    void unSegundoPagoSobreUnPedidoYaPagadoNoCoincideYAvisa() {
        pedido.setEstado(EstadoDePedido.PAGADO);
        when(mercadoPago.consultarPago(PAGO)).thenReturn(Optional.of(pago("approved", "ARS", "15050", "id-publico-7")));

        servicio.procesarAviso(firma(PAGO), REQUEST_ID, PAGO, "payment");

        assertThat(pagoGuardado().isCoincide()).isFalse();
        verify(avisos).pagoQueNoCoincide(PAGO, 7L);
        verify(avisos, never()).pedidoPagado(any());
    }

    @Test
    void laFirmaSeValidaAntesQueElTipoDeAviso() {
        assertThatThrownBy(() -> servicio.procesarAviso("ts=" + TS + ",v1=abc", REQUEST_ID, PAGO, "merchant_order"))
                .isInstanceOf(FirmaInvalidaException.class);
    }

    @Test
    void unAvisoDePagoSinIdNoHaceNada() {
        servicio.procesarAviso(firma(""), REQUEST_ID, "", "payment");

        verifyNoInteractions(mercadoPago, avisos);
    }

    @Test
    void unPagoSobreUnPedidoVencidoNoCoincide() {
        pedido.setEstado(EstadoDePedido.VENCIDO);
        when(mercadoPago.consultarPago(PAGO)).thenReturn(Optional.of(pago("approved", "ARS", "15050", "id-publico-7")));

        servicio.procesarAviso(firma(PAGO), REQUEST_ID, PAGO, "payment");

        assertThat(pedido.getEstado()).isEqualTo(EstadoDePedido.VENCIDO);
        assertThat(pagoGuardado().isCoincide()).isFalse();
        verify(avisos).pagoQueNoCoincide(PAGO, 7L);
    }

    @Test
    void unPagoQueNoEsDeNingunPedidoSeGuardaSinPedidoYAvisa() {
        when(pedidos.findConLineasPorIdPublico(anyString())).thenReturn(Optional.empty());
        when(mercadoPago.consultarPago(PAGO)).thenReturn(Optional.of(pago("approved", "ARS", "15050", "otro")));

        servicio.procesarAviso(firma(PAGO), REQUEST_ID, PAGO, "payment");

        assertThat(pagoGuardado().getPedidoNumero()).isNull();
        verify(avisos).pagoQueNoCoincide(PAGO, null);
    }

    @Test
    void sinSecretoConfiguradoTodoAvisoSeRechaza() {
        PagoDePedidoServiceImpl sinSecreto =
                new PagoDePedidoServiceImpl("", mercadoPago, pagos, pedidos, avisos, Clock.fixed(AHORA, ZoneOffset.UTC),
                TransactionOperations.withoutTransaction());

        assertThatThrownBy(() -> sinSecreto.procesarAviso(firma(PAGO), REQUEST_ID, PAGO, "payment"))
                .isInstanceOf(FirmaInvalidaException.class);
    }

    private PagoDeMercadoPago pagoGuardado() {
        ArgumentCaptor<PagoDeMercadoPago> captor = ArgumentCaptor.forClass(PagoDeMercadoPago.class);
        verify(pagos).save(captor.capture());
        return captor.getValue();
    }

    private static PagoConsultado pago(String estado, String moneda, String monto, String referencia) {
        return new PagoConsultado(PAGO, estado, moneda, new BigDecimal(monto), referencia);
    }

    private static String firma(String dataId) {
        return firma(dataId, TS);
    }

    private static String firma(String dataId, String ts) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRETO.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String manifiesto = "id:" + dataId + ";request-id:" + REQUEST_ID + ";ts:" + ts + ";";
            return "ts=" + ts + ",v1=" + HexFormat.of().formatHex(mac.doFinal(manifiesto.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
