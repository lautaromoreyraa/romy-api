package com.catalogo.api.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.dto.request.ProveedorRequest;
import com.catalogo.api.dto.response.ProveedorResponse;
import com.catalogo.api.service.jwt.JwtService;
import com.catalogo.api.service.proveedor.ProveedorService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AdminProveedorController.class)
@AutoConfigureMockMvc(addFilters = false)
class AdminProveedorControllerTest {

    private static final String RUTA = "/api/admin/proveedores";
    private static final ProveedorRequest DATOS = new ProveedorRequest("Sur", "https://sur.test/p", null);
    private static final ProveedorResponse SUR = new ProveedorResponse(7L, "Sur", "https://sur.test/p", null);
    private static final String CUERPO = """
            {"nombre":"Sur","urlDePlanilla":"https://sur.test/p"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ProveedorService servicio;

    @MockitoBean
    private JwtService jwtService;

    @Test
    void listaLosProveedoresConSusDatosDePlanilla() throws Exception {
        when(servicio.listar()).thenReturn(List.of(SUR));
        mvc.perform(get(RUTA)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nombre").value("Sur"))
                .andExpect(jsonPath("$[0].urlDePlanilla").value("https://sur.test/p"));
    }

    @Test
    void crearDevuelve201ConElIdAsignado() throws Exception {
        when(servicio.crear(DATOS)).thenReturn(SUR);
        mvc.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(7));
    }

    @Test
    void editarUsaElIdDeLaRutaYDevuelve200() throws Exception {
        when(servicio.editar(7L, DATOS)).thenReturn(SUR);
        mvc.perform(put(RUTA + "/7").contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Sur"));
    }
}
