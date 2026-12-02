package com.catalogo.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.dto.response.BusinessConfigResponse;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.service.businessConfig.BusinessConfigService;
import com.catalogo.api.service.jwt.JwtService;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(BusinessConfigController.class)
@AutoConfigureMockMvc(addFilters = false)
class BusinessConfigControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BusinessConfigService businessConfigService;

    @MockitoBean
    private JwtService jwtService;

    @Test
    void getConfig_returns200WithBody_whenConfigExists() throws Exception {
        when(businessConfigService.getConfig()).thenReturn(new BusinessConfigResponse(
                "Tano", "https://res.cloudinary.com/demo/tano-logo.png", "5493624123456", "ARS",
                "Av. 9 de Julio 1234, Resistencia"));

        mockMvc.perform(get("/api/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Tano"))
                .andExpect(jsonPath("$.currency").value("ARS"));
    }

    @Test
    void getConfig_returns404_whenConfigMissing() throws Exception {
        when(businessConfigService.getConfig()).thenThrow(new ResourceNotFoundException("Business config is not set up yet."));

        mockMvc.perform(get("/api/config"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Not Found"));
    }

    @Test
    void laConfiguracionPublicaNoExponeElMargen() throws Exception {
        when(businessConfigService.getConfig()).thenReturn(new BusinessConfigResponse(
                "Tano", "https://res.cloudinary.com/demo/tano-logo.png", "5493624123456", "ARS",
                "Av. 9 de Julio 1234, Resistencia"));

        mockMvc.perform(get("/api/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.margenPorcentaje").doesNotExist());
    }

    @Test
    void laRespuestaPublicaNoTieneUnCampoParaElMargen() {
        assertThat(Arrays.stream(BusinessConfigResponse.class.getRecordComponents()).map(RecordComponent::getName))
                .noneMatch(nombre -> nombre.toLowerCase().contains("margen"));
    }

    @Test
    void laConfiguracionPublicaDevuelveLaDireccionDelNegocio() throws Exception {
        when(businessConfigService.getConfig()).thenReturn(new BusinessConfigResponse(
                "Tano", null, "5493624123456", "ARS", "Av. 9 de Julio 1234, Resistencia"));

        mockMvc.perform(get("/api/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.direccion").value("Av. 9 de Julio 1234, Resistencia"));
    }

    @Test
    void sinDireccionCargadaLaConfiguracionPublicaLaDevuelveNula() throws Exception {
        when(businessConfigService.getConfig()).thenReturn(new BusinessConfigResponse(
                "Tano", null, "5493624123456", "ARS", null));

        mockMvc.perform(get("/api/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.direccion").value(nullValue()));
    }
}
