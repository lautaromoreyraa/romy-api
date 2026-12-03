package com.catalogo.api.controller;

import com.catalogo.api.dto.request.PedidoRequest;
import com.catalogo.api.dto.response.PedidoCreadoResponse;
import com.catalogo.api.dto.response.PedidoPublicoResponse;
import com.catalogo.api.service.pedido.PedidoService;
import com.catalogo.api.util.IpDelClienteUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pedidos")
@RequiredArgsConstructor
public class PedidoController {

    private final PedidoService pedidoService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PedidoCreadoResponse crear(@Valid @RequestBody PedidoRequest request, HttpServletRequest http) {
        return pedidoService.crear(request, IpDelClienteUtil.de(http));
    }

    @GetMapping("/{idPublico}")
    public PedidoPublicoResponse consultar(@PathVariable String idPublico) {
        return pedidoService.consultarPublico(idPublico);
    }
}
