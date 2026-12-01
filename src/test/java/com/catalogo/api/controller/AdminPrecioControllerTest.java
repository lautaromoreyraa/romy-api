package com.catalogo.api.controller;

import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.dto.response.SincronizacionDePreciosResponse;
import com.catalogo.api.service.jwt.JwtService;
import com.catalogo.api.service.precio.SincronizacionDePreciosService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AdminPrecioController.class)
@AutoConfigureMockMvc(addFilters = false)
class AdminPrecioControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SincronizacionDePreciosService sincronizacionDePreciosService;

    @MockitoBean
    private JwtService jwtService;

    @Test
    void sincronizarDevuelve200ConElResumenDeLaSincronizacion() throws Exception {
        when(sincronizacionDePreciosService.sincronizar()).thenReturn(
                new SincronizacionDePreciosResponse(3, 2, List.of("CAL-01", "ESP-02"), List.of(4, 9)));

        mockMvc.perform(post("/api/admin/precios/sincronizar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actualizados").value(3))
                .andExpect(jsonPath("$.sinCambios").value(2))
                .andExpect(jsonPath("$.codigosSinProducto[0]").value("CAL-01"))
                .andExpect(jsonPath("$.codigosSinProducto[1]").value("ESP-02"))
                .andExpect(jsonPath("$.filasInvalidas[0]").value(4))
                .andExpect(jsonPath("$.filasInvalidas[1]").value(9));

        verify(sincronizacionDePreciosService, times(1)).sincronizar();
    }

    @Test
    void sincronizarUsaLaSincronizacionManualYNoLaQueRespetaLaVigencia() throws Exception {
        when(sincronizacionDePreciosService.sincronizar()).thenReturn(
                new SincronizacionDePreciosResponse(0, 0, List.of(), List.of()));

        mockMvc.perform(post("/api/admin/precios/sincronizar"))
                .andExpect(status().isOk());

        verify(sincronizacionDePreciosService, times(0)).sincronizarSiVencio();
    }
}
