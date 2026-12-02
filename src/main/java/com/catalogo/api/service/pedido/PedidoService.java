package com.catalogo.api.service.pedido;

import com.catalogo.api.dto.request.ConfirmacionDePedidoRequest;
import com.catalogo.api.dto.request.PedidoRequest;
import com.catalogo.api.dto.response.PedidoAdminResponse;
import com.catalogo.api.dto.response.PedidoCreadoResponse;
import com.catalogo.api.dto.response.PedidoPublicoResponse;
import com.catalogo.api.dto.response.PedidoResumenResponse;
import com.catalogo.api.enumeration.EstadoDePedido;
import java.util.List;

public interface PedidoService {

    PedidoCreadoResponse crear(PedidoRequest request, String ip);

    PedidoPublicoResponse consultarPublico(String idPublico);

    List<PedidoResumenResponse> listar(EstadoDePedido estado);

    PedidoAdminResponse detalle(Long numero);

    PedidoAdminResponse confirmar(Long numero, ConfirmacionDePedidoRequest request);

    PedidoAdminResponse rechazar(Long numero);

    PedidoAdminResponse entregar(Long numero);

    int vencerConfirmadosViejos();
}
