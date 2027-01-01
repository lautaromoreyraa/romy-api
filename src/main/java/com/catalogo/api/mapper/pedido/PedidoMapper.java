package com.catalogo.api.mapper.pedido;

import com.catalogo.api.domain.Pedido;
import com.catalogo.api.dto.response.PedidoAdminResponse;
import com.catalogo.api.dto.response.PedidoPublicoResponse;
import com.catalogo.api.dto.response.PedidoResumenResponse;

public interface PedidoMapper {

    PedidoPublicoResponse toPublicoResponse(Pedido pedido, String linkDePago);

    PedidoResumenResponse toResumenResponse(Pedido pedido);

    PedidoAdminResponse toAdminResponse(Pedido pedido, String linkDePago);
}
