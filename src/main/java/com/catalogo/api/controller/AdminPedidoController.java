package com.catalogo.api.controller;

import com.catalogo.api.dto.request.ConfirmacionDePedidoRequest;
import com.catalogo.api.dto.response.PedidoAdminResponse;
import com.catalogo.api.dto.response.PedidoResumenResponse;
import com.catalogo.api.enumeration.EstadoDePedido;
import com.catalogo.api.service.pedido.PedidoService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/pedidos")
@RequiredArgsConstructor
public class AdminPedidoController {

    private final PedidoService pedidoService;

    @GetMapping
    public List<PedidoResumenResponse> listar(@RequestParam(required = false) EstadoDePedido estado) {
        return pedidoService.listar(estado);
    }

    @GetMapping("/{numero}")
    public PedidoAdminResponse detalle(@PathVariable Long numero) {
        return pedidoService.detalle(numero);
    }

    @PostMapping("/{numero}/confirmar")
    public PedidoAdminResponse confirmar(@PathVariable Long numero, @Valid @RequestBody ConfirmacionDePedidoRequest request) {
        return pedidoService.confirmar(numero, request);
    }

    @PostMapping("/{numero}/rechazar")
    public PedidoAdminResponse rechazar(@PathVariable Long numero) {
        return pedidoService.rechazar(numero);
    }

    @PostMapping("/{numero}/entregar")
    public PedidoAdminResponse entregar(@PathVariable Long numero) {
        return pedidoService.entregar(numero);
    }
}
