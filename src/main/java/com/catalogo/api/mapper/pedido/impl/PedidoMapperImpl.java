package com.catalogo.api.mapper.pedido.impl;

import com.catalogo.api.domain.LineaDePedido;
import com.catalogo.api.domain.Pedido;
import com.catalogo.api.dto.response.LineaDePedidoPublicaResponse;
import com.catalogo.api.dto.response.LineaDePedidoResponse;
import com.catalogo.api.dto.response.PedidoAdminResponse;
import com.catalogo.api.dto.response.PedidoPublicoResponse;
import com.catalogo.api.dto.response.PedidoResumenResponse;
import com.catalogo.api.enumeration.EstadoDePedido;
import com.catalogo.api.mapper.pedido.PedidoMapper;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class PedidoMapperImpl implements PedidoMapper {

    @Override
    public PedidoPublicoResponse toPublicoResponse(Pedido pedido) {
        String link = pedido.getEstado() == EstadoDePedido.CONFIRMADO ? pedido.getLinkDePago() : null;
        return new PedidoPublicoResponse(
                pedido.getNumero(),
                pedido.getEstado(),
                pedido.getFormaDeEntrega(),
                pedido.getLineas().stream().map(PedidoMapperImpl::lineaPublica).toList(),
                pedido.getCostoDeEnvio(),
                pedido.getTotal(),
                link,
                pedido.getVenceEn());
    }

    @Override
    public PedidoResumenResponse toResumenResponse(Pedido pedido) {
        return new PedidoResumenResponse(
                pedido.getNumero(),
                pedido.getEstado(),
                pedido.getNombreDelCliente(),
                pedido.getFormaDeEntrega(),
                pedido.getTotal(),
                pedido.getCreadoEn());
    }

    @Override
    public PedidoAdminResponse toAdminResponse(Pedido pedido) {
        return new PedidoAdminResponse(
                pedido.getNumero(),
                pedido.getIdPublico(),
                pedido.getEstado(),
                pedido.getNombreDelCliente(),
                pedido.getTelefono(),
                pedido.getFormaDeEntrega(),
                pedido.getDireccion(),
                pedido.getLatitud(),
                pedido.getLongitud(),
                pedido.getNota(),
                lineas(pedido),
                pedido.getCostoDeEnvio(),
                pedido.getTotal(),
                pedido.getLinkDePago(),
                pedido.getCreadoEn(),
                pedido.getConfirmadoEn(),
                pedido.getVenceEn(),
                pedido.getPagadoEn(),
                pedido.getEntregadoEn(),
                pedido.getRechazadoEn());
    }

    private static List<LineaDePedidoResponse> lineas(Pedido pedido) {
        return pedido.getLineas().stream().map(PedidoMapperImpl::linea).toList();
    }

    private static LineaDePedidoResponse linea(LineaDePedido linea) {
        return new LineaDePedidoResponse(
                linea.getId(),
                linea.getProductoId(),
                linea.getCodigo(),
                linea.getNombre(),
                linea.getPrecioUnitario(),
                linea.getCantidad(),
                linea.subtotal());
    }

    private static LineaDePedidoPublicaResponse lineaPublica(LineaDePedido linea) {
        return new LineaDePedidoPublicaResponse(
                linea.getId(),
                linea.getProductoId(),
                linea.getNombre(),
                linea.getPrecioUnitario(),
                linea.getCantidad(),
                linea.subtotal());
    }
}
