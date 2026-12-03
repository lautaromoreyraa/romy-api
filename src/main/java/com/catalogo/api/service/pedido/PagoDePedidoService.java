package com.catalogo.api.service.pedido;

public interface PagoDePedidoService {

    void procesarAviso(String xSignature, String xRequestId, String dataId, String tipo);
}
