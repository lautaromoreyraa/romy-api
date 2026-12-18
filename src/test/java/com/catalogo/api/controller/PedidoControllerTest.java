package com.catalogo.api.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.dto.response.PedidoCreadoResponse;
import com.catalogo.api.dto.response.PedidoPublicoResponse;
import com.catalogo.api.enumeration.EstadoDePedido;
import com.catalogo.api.enumeration.FormaDeEntrega;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.service.jwt.JwtService;
import com.catalogo.api.service.pedido.PedidoService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(PedidoController.class)
@AutoConfigureMockMvc(addFilters = false)
class PedidoControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PedidoService pedidoService;

    @MockitoBean
    private JwtService jwtService;

    private static final String PEDIDO = """
            {
              "turnstileToken":"prueba",
              "nombre":"Ana",
              "telefono":"3624123456",
              "formaDeEntrega":"RETIRO",
              "lineas":[{"productoId":3,"cantidad":2}]
            }
            """;

    @Test
    void creaElPedidoConLaIpDeCloudflareYDevuelveLosDatosCon201() throws Exception {
        when(pedidoService.crear(any(), eq("192.0.2.10")))
                .thenReturn(new PedidoCreadoResponse(42L, "abc", BigDecimal.valueOf(1500)));

        mockMvc.perform(post("/api/pedidos")
                        .header("CF-Connecting-IP", "192.0.2.10")
                        .contentType(MediaType.APPLICATION_JSON).content(PEDIDO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.numero").value(42))
                .andExpect(jsonPath("$.idPublico").value("abc"))
                .andExpect(jsonPath("$.total").value(1500));
    }

    @Test
    void devuelve400ConErrorDeNombreSiFaltaElNombre() throws Exception {
        mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON)
                        .content(PEDIDO.replace("\"nombre\":\"Ana\",", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.nombre").isNotEmpty());
        verifyNoInteractions(pedidoService);
    }

    @Test
    void devuelve400ConErrorDeTokenSiFaltaElToken() throws Exception {
        mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON)
                        .content(PEDIDO.replace("\"turnstileToken\":\"prueba\",", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.turnstileToken").isNotEmpty());
        verifyNoInteractions(pedidoService);
    }

    @Test
    void consultaElPedidoPorIdPublico() throws Exception {
        when(pedidoService.consultarPublico("abc")).thenReturn(new PedidoPublicoResponse(
                42L, EstadoDePedido.NUEVO, FormaDeEntrega.RETIRO, List.of(),
                BigDecimal.ZERO, BigDecimal.valueOf(1500), null, null));

        mockMvc.perform(get("/api/pedidos/abc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value(42))
                .andExpect(jsonPath("$.estado").value("NUEVO"));
    }

    @Test
    void devuelve404SiElIdPublicoNoExiste() throws Exception {
        when(pedidoService.consultarPublico("ausente")).thenThrow(new ResourceNotFoundException("Pedido no encontrado"));

        mockMvc.perform(get("/api/pedidos/ausente")).andExpect(status().isNotFound());
    }
}
