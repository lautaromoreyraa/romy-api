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
        when(sincronizacionDePreciosService.sincronizar(null)).thenReturn(List.of(
                new SincronizacionDePreciosResponse(1L, "Principal", 3, 2, List.of("CAL-01", "ESP-02"), List.of(4, 9))));

        mockMvc.perform(post("/api/admin/precios/sincronizar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].actualizados").value(3))
                .andExpect(jsonPath("$[0].sinCambios").value(2))
                .andExpect(jsonPath("$[0].codigosSinProducto[0]").value("CAL-01"))
                .andExpect(jsonPath("$[0].codigosSinProducto[1]").value("ESP-02"))
                .andExpect(jsonPath("$[0].filasInvalidas[0]").value(4))
                .andExpect(jsonPath("$[0].filasInvalidas[1]").value(9));

        verify(sincronizacionDePreciosService, times(1)).sincronizar(null);
    }

    @Test
    void sincronizarUsaLaSincronizacionManualYNoLaQueRespetaLaVigencia() throws Exception {
        when(sincronizacionDePreciosService.sincronizar(8L)).thenReturn(List.of(
                new SincronizacionDePreciosResponse(8L, "Otro", 0, 0, List.of(), List.of())));

        mockMvc.perform(post("/api/admin/precios/sincronizar").param("proveedorId", "8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].proveedorId").value(8))
                .andExpect(jsonPath("$[0].nombre").value("Otro"));

        verify(sincronizacionDePreciosService, times(0)).sincronizarSiVencio();
    }
}
