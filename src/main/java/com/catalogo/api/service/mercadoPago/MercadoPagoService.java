package com.catalogo.api.service.mercadoPago;

import com.catalogo.api.domain.Pedido;
import java.util.Optional;

public interface MercadoPagoService {

    boolean configurado();

    PreferenciaDePago crearPreferencia(Pedido pedido);

    Optional<PagoConsultado> consultarPago(String pagoId);

    void vencerPreferencia(String preferenciaId);
}
