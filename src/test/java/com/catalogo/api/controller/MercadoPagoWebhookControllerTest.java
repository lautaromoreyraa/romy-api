package com.catalogo.api.controller;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.exception.FirmaInvalidaException;
import com.catalogo.api.service.jwt.JwtService;
import com.catalogo.api.service.pedido.PagoDePedidoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(MercadoPagoWebhookController.class)
@AutoConfigureMockMvc(addFilters = false)
class MercadoPagoWebhookControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PagoDePedidoService pagoDePedidoService;

    @MockitoBean
    private JwtService jwtService;

    @Test
    void delegaLaFirmaElIdDeSolicitudElIdDelPagoYElTipoYDevuelve200() throws Exception {
        mockMvc.perform(post("/api/webhooks/mercadopago")
                        .header("x-signature", "firma")
                        .header("x-request-id", "solicitud")
                        .queryParam("data.id", "123")
                        .queryParam("type", "payment"))
                .andExpect(status().isOk());

        verify(pagoDePedidoService).procesarAviso("firma", "solicitud", "123", "payment");
    }

    @Test
    void devuelve401SiElServicioRechazaLaFirma() throws Exception {
        doThrow(new FirmaInvalidaException()).when(pagoDePedidoService)
                .procesarAviso("incorrecta", "solicitud", "123", "payment");

        mockMvc.perform(post("/api/webhooks/mercadopago")
                        .header("x-signature", "incorrecta")
                        .header("x-request-id", "solicitud")
                        .queryParam("data.id", "123")
                        .queryParam("type", "payment"))
                .andExpect(status().isUnauthorized());
    }
}
