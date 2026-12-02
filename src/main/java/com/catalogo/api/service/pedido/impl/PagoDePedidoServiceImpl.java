package com.catalogo.api.service.pedido.impl;

import com.catalogo.api.domain.PagoDeMercadoPago;
import com.catalogo.api.domain.Pedido;
import com.catalogo.api.enumeration.EstadoDePedido;
import com.catalogo.api.exception.FirmaInvalidaException;
import com.catalogo.api.repository.PagoDeMercadoPagoRepository;
import com.catalogo.api.repository.PedidoRepository;
import com.catalogo.api.service.aviso.AvisoService;
import com.catalogo.api.service.mercadoPago.MercadoPagoService;
import com.catalogo.api.service.mercadoPago.PagoConsultado;
import com.catalogo.api.service.pedido.PagoDePedidoService;
import com.catalogo.api.util.FirmaDeMercadoPagoUtil;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PagoDePedidoServiceImpl implements PagoDePedidoService {

    private static final String TIPO_PAGO = "payment";
    private static final String APROBADO = "approved";
    private static final String PESOS = "ARS";

    private final String secreto;
    private final MercadoPagoService mercadoPago;
    private final PagoDeMercadoPagoRepository pagoRepository;
    private final PedidoRepository pedidoRepository;
    private final AvisoService avisos;
    private final Clock reloj;

    public PagoDePedidoServiceImpl(
            @Value("${app.mercadopago.webhook-secret}") String secreto,
            MercadoPagoService mercadoPago,
            PagoDeMercadoPagoRepository pagoRepository,
            PedidoRepository pedidoRepository,
            AvisoService avisos,
            Clock reloj) {
        this.secreto = secreto == null ? "" : secreto.strip();
        this.mercadoPago = mercadoPago;
        this.pagoRepository = pagoRepository;
        this.pedidoRepository = pedidoRepository;
        this.avisos = avisos;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public void procesarAviso(String xSignature, String xRequestId, String dataId, String tipo) {
        if (!FirmaDeMercadoPagoUtil.valida(xSignature, xRequestId, dataId, secreto)) {
            throw new FirmaInvalidaException();
        }
        if (!TIPO_PAGO.equals(tipo) || dataId == null || dataId.isBlank()) {
            return;
        }
        if (pagoRepository.existsByPagoId(dataId)) {
            return;
        }
        Optional<PagoConsultado> consultado = mercadoPago.consultarPago(dataId);
        if (consultado.isEmpty() || !APROBADO.equals(consultado.get().estado())) {
            return;
        }
        PagoConsultado pago = consultado.get();
        Optional<Pedido> pedido = pago.referenciaExterna() == null
                ? Optional.empty()
                : pedidoRepository.findConLineasPorIdPublico(pago.referenciaExterna());
        boolean coincide = pedido.isPresent()
                && pedido.get().getEstado() == EstadoDePedido.CONFIRMADO
                && PESOS.equals(pago.moneda())
                && pago.monto() != null
                && pago.monto().compareTo(pedido.get().getTotal()) == 0;
        Instant ahora = reloj.instant();
        pagoRepository.save(PagoDeMercadoPago.builder()
                .pagoId(dataId)
                .pedidoNumero(pedido.map(Pedido::getNumero).orElse(null))
                .monto(pago.monto() == null ? BigDecimal.ZERO : pago.monto())
                .moneda(pago.moneda() == null ? "" : pago.moneda())
                .coincide(coincide)
                .recibidoEn(ahora)
                .build());
        if (coincide) {
            Pedido pagado = pedido.get();
            pagado.setEstado(EstadoDePedido.PAGADO);
            pagado.setPagadoEn(ahora);
            avisos.pedidoPagado(pagado);
        } else {
            avisos.pagoQueNoCoincide(dataId, pedido.map(Pedido::getNumero).orElse(null));
        }
    }
}
