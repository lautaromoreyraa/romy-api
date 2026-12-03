package com.catalogo.api.service.aviso;

import com.catalogo.api.domain.Pedido;

public interface AvisoService {

    void pedidoNuevo(Pedido pedido);

    void pedidoPagado(Pedido pedido);

    void pagoQueNoCoincide(String pagoId, Long numero);
}
