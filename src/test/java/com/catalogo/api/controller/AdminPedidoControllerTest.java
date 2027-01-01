package com.catalogo.api.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.dto.request.ConfirmacionDePedidoRequest;
import com.catalogo.api.dto.request.LineaQueQuedaRequest;
import com.catalogo.api.dto.response.PedidoAdminResponse;
import com.catalogo.api.dto.response.PedidoResumenResponse;
import com.catalogo.api.enumeration.EstadoDePedido;
import com.catalogo.api.enumeration.FormaDeEntrega;
import com.catalogo.api.exception.ConflictException;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.security.AdminAuthenticationEntryPoint;
import com.catalogo.api.security.SecurityConfig;
import com.catalogo.api.service.jwt.JwtService;
import com.catalogo.api.service.pedido.PedidoService;
import jakarta.servlet.Filter;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.context.WebApplicationContext;

@WebMvcTest(AdminPedidoController.class)
@TestPropertySource(properties = "app.admin.username=admin")
@AutoConfigureMockMvc(addFilters = false)
@Import({SecurityConfig.class, AdminAuthenticationEntryPoint.class})
class AdminPedidoControllerTest {

    private MockMvc mockMvc;

    @MockitoBean
    private PedidoService pedidoService;

    @MockitoBean
    private JwtService jwtService;

    private static final ConfirmacionDePedidoRequest CONFIRMACION =
            new ConfirmacionDePedidoRequest(List.of(new LineaQueQuedaRequest(7L, 2)), null);

    @BeforeEach
    void configurarSeguridad(@Autowired WebApplicationContext contexto,
            @Autowired @Qualifier("springSecurityFilterChain") Filter seguridad) {
        mockMvc = MockMvcBuilders.webAppContextSetup(contexto).addFilters(seguridad).build();
    }

    @Test
    void listaLosPedidosSinFiltro() throws Exception {
        when(pedidoService.listar(null)).thenReturn(List.of(resumen(EstadoDePedido.NUEVO)));

        mockMvc.perform(autenticado(get("/api/admin/pedidos")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].numero").value(42))
                .andExpect(jsonPath("$[0].estado").value("NUEVO"));
    }

    @Test
    void listaLosPedidosFiltradosPorEstado() throws Exception {
        when(pedidoService.listar(EstadoDePedido.PAGADO)).thenReturn(List.of(resumen(EstadoDePedido.PAGADO)));

        mockMvc.perform(autenticado(get("/api/admin/pedidos").param("estado", "PAGADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].estado").value("PAGADO"));
    }

    @Test
    void devuelveElDetalleDelPedido() throws Exception {
        when(pedidoService.detalle(42L)).thenReturn(pedido(EstadoDePedido.NUEVO));

        mockMvc.perform(autenticado(get("/api/admin/pedidos/42")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value(42))
                .andExpect(jsonPath("$.estado").value("NUEVO"));
    }

    @Test
    void devuelve404AlConsultarElDetalleDeUnPedidoInexistente() throws Exception {
        when(pedidoService.detalle(42L)).thenThrow(new ResourceNotFoundException("Pedido no encontrado"));

        mockMvc.perform(autenticado(get("/api/admin/pedidos/42"))).andExpect(status().isNotFound());
    }

    @Test
    void confirmaElPedido() throws Exception {
        when(pedidoService.confirmar(42L, CONFIRMACION)).thenReturn(pedido(EstadoDePedido.CONFIRMADO));

        mockMvc.perform(autenticado(confirmar()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value(42))
                .andExpect(jsonPath("$.estado").value("CONFIRMADO"));
    }

    @Test
    void devuelve404AlConfirmarUnPedidoInexistente() throws Exception {
        when(pedidoService.confirmar(42L, CONFIRMACION)).thenThrow(new ResourceNotFoundException("Pedido no encontrado"));

        mockMvc.perform(autenticado(confirmar())).andExpect(status().isNotFound());
    }

    @Test
    void devuelve409AlConfirmarUnPedidoEnEstadoIncompatible() throws Exception {
        when(pedidoService.confirmar(42L, CONFIRMACION)).thenThrow(new ConflictException("Estado incompatible"));

        mockMvc.perform(autenticado(confirmar())).andExpect(status().isConflict());
    }

    @Test
    void rechazaElPedido() throws Exception {
        when(pedidoService.rechazar(42L)).thenReturn(pedido(EstadoDePedido.RECHAZADO));

        mockMvc.perform(autenticado(post("/api/admin/pedidos/42/rechazar")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value(42))
                .andExpect(jsonPath("$.estado").value("RECHAZADO"));
    }

    @Test
    void devuelve404AlRechazarUnPedidoInexistente() throws Exception {
        when(pedidoService.rechazar(42L)).thenThrow(new ResourceNotFoundException("Pedido no encontrado"));

        mockMvc.perform(autenticado(post("/api/admin/pedidos/42/rechazar"))).andExpect(status().isNotFound());
    }

    @Test
    void devuelve409AlRechazarUnPedidoEnEstadoIncompatible() throws Exception {
        when(pedidoService.rechazar(42L)).thenThrow(new ConflictException("Estado incompatible"));

        mockMvc.perform(autenticado(post("/api/admin/pedidos/42/rechazar"))).andExpect(status().isConflict());
    }

    @Test
    void entregaElPedido() throws Exception {
        when(pedidoService.entregar(42L)).thenReturn(pedido(EstadoDePedido.ENTREGADO));

        mockMvc.perform(autenticado(post("/api/admin/pedidos/42/entregar")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value(42))
                .andExpect(jsonPath("$.estado").value("ENTREGADO"));
    }

    @Test
    void devuelve404AlEntregarUnPedidoInexistente() throws Exception {
        when(pedidoService.entregar(42L)).thenThrow(new ResourceNotFoundException("Pedido no encontrado"));

        mockMvc.perform(autenticado(post("/api/admin/pedidos/42/entregar"))).andExpect(status().isNotFound());
    }

    @Test
    void devuelve409AlEntregarUnPedidoEnEstadoIncompatible() throws Exception {
        when(pedidoService.entregar(42L)).thenThrow(new ConflictException("Estado incompatible"));

        mockMvc.perform(autenticado(post("/api/admin/pedidos/42/entregar"))).andExpect(status().isConflict());
    }

    @Test
    void devuelve401SinTokenEnTodasLasRutasDelPanelDePedidos() throws Exception {
        mockMvc.perform(get("/api/admin/pedidos")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/pedidos/42")).andExpect(status().isUnauthorized());
        mockMvc.perform(confirmar()).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/pedidos/42/rechazar")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/pedidos/42/entregar")).andExpect(status().isUnauthorized());
        verifyNoInteractions(pedidoService);
    }

    private MockHttpServletRequestBuilder autenticado(MockHttpServletRequestBuilder solicitud) {
        when(jwtService.validateAndGetSubject("prueba")).thenReturn("admin");
        return solicitud.header("Authorization", "Bearer prueba");
    }

    private MockHttpServletRequestBuilder confirmar() {
        return post("/api/admin/pedidos/42/confirmar").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"lineas":[{"lineaId":7,"cantidad":2}]}
                        """);
    }

    private PedidoResumenResponse resumen(EstadoDePedido estado) {
        return new PedidoResumenResponse(42L, estado, "Ana", FormaDeEntrega.RETIRO, BigDecimal.TEN, Instant.EPOCH);
    }

    private PedidoAdminResponse pedido(EstadoDePedido estado) {
        return new PedidoAdminResponse(42L, "abc", estado, "Ana", "3624123456", FormaDeEntrega.RETIRO,
                null, null, null, null, List.of(), BigDecimal.ZERO, BigDecimal.TEN, null,
                Instant.EPOCH, null, null, null, null, null);
    }
}
