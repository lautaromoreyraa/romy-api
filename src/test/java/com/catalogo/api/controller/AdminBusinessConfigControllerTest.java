package com.catalogo.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.dto.request.BusinessConfigUpdateRequest;
import com.catalogo.api.dto.request.MargenRequest;
import com.catalogo.api.dto.response.AdminBusinessConfigResponse;
import com.catalogo.api.service.businessConfig.BusinessConfigService;
import com.catalogo.api.service.jwt.JwtService;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AdminBusinessConfigController.class)
@AutoConfigureMockMvc(addFilters = false)
class AdminBusinessConfigControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BusinessConfigService businessConfigService;

    @MockitoBean
    private JwtService jwtService;

    private static final String VALID_BODY = """
            {
              "name": "Tano",
              "logoUrl": "https://res.cloudinary.com/demo/logo.png",
              "whatsappNumber": "5493624123456"
            }""";

    private static AdminBusinessConfigResponse respuesta(String margen) {
        return new AdminBusinessConfigResponse(
                "Tano", "https://res.cloudinary.com/demo/logo.png", "5493624123456", "ARS", new BigDecimal(margen),
                "Av. 9 de Julio 1234, Resistencia", null, null, null, null);
    }

    private static String cuerpoConDireccion(String direccionJson) {
        return cuerpoCon("direccion", direccionJson);
    }

    @Test
    void updateConfig_returns200_whenPayloadIsValid() throws Exception {
        when(businessConfigService.updateConfig(any())).thenReturn(respuesta("40"));

        mockMvc.perform(put("/api/admin/business-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Tano"));
    }

    @Test
    void updateConfig_returns400_whenWhatsappNumberHasNonDigitCharacters() throws Exception {
        String body = VALID_BODY.replace("5493624123456", "+54 9 362-412-3456");

        mockMvc.perform(put("/api/admin/business-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.whatsappNumber").exists());
    }

    @Test
    void elPedidoGeneralNoIncluyeMonedaNiMargen() {
        assertThat(BusinessConfigUpdateRequest.class.getRecordComponents())
                .extracting(java.lang.reflect.RecordComponent::getName)
                .doesNotContain("currency", "margenPorcentaje");
    }

    @Test
    void updateConfig_returns400_whenNameIsBlank() throws Exception {
        String body = VALID_BODY.replace("\"Tano\"", "\"\"");

        mockMvc.perform(put("/api/admin/business-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.name").exists());
    }

    @Test
    void obtenerLaConfiguracionDelPanelDevuelveElMargen() throws Exception {
        when(businessConfigService.getAdminConfig()).thenReturn(respuesta("35.50"));

        mockMvc.perform(get("/api/admin/business-config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Tano"))
                .andExpect(jsonPath("$.whatsappNumber").value("5493624123456"))
                .andExpect(jsonPath("$.currency").value("ARS"))
                .andExpect(jsonPath("$.margenPorcentaje").value(35.50));
    }

    @Test
    void actualizarDevuelveElMargenGuardado() throws Exception {
        when(businessConfigService.updateConfig(any())).thenReturn(respuesta("40"));

        mockMvc.perform(put("/api/admin/business-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.margenPorcentaje").value(40));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "500", "0.01", "499.99", "12.5"})
    void aceptaMargenesDeCeroAQuinientosEnLaRutaDeMargen(String margen) throws Exception {
        mockMvc.perform(put("/api/admin/business-config/margen")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"margenPorcentaje\":" + margen + "}"))
                .andExpect(status().isOk());

        ArgumentCaptor<MargenRequest> pedido = ArgumentCaptor.forClass(MargenRequest.class);
        verify(businessConfigService).actualizarMargen(pedido.capture());
        assertThat(pedido.getValue().margenPorcentaje()).isEqualByComparingTo(margen);
        verify(businessConfigService, never()).updateConfig(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "-10", "500.01", "1000", "null"})
    void rechazaMargenesNulosOFueraDeRango(String margen) throws Exception {
        mockMvc.perform(put("/api/admin/business-config/margen")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"margenPorcentaje\":" + margen + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.margenPorcentaje").exists());
    }

    @Test
    void rechazaLaActualizacionDeMargenSinPorcentaje() throws Exception {
        mockMvc.perform(put("/api/admin/business-config/margen")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.margenPorcentaje").exists());
    }

    @Test
    void obtenerLaConfiguracionDelPanelDevuelveLaDireccion() throws Exception {
        when(businessConfigService.getAdminConfig()).thenReturn(respuesta("40"));

        mockMvc.perform(get("/api/admin/business-config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.direccion").value("Av. 9 de Julio 1234, Resistencia"));
    }

    @Test
    void actualizarDevuelveLaDireccionGuardada() throws Exception {
        when(businessConfigService.updateConfig(any())).thenReturn(respuesta("40"));

        mockMvc.perform(put("/api/admin/business-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoConDireccion("\"Av. 9 de Julio 1234, Resistencia\"")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.direccion").value("Av. 9 de Julio 1234, Resistencia"));
    }

    @Test
    void actualizarLePasaLaDireccionAlServicio() throws Exception {
        when(businessConfigService.updateConfig(any())).thenReturn(respuesta("40"));

        mockMvc.perform(put("/api/admin/business-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoConDireccion("\"Güemes 456\"")))
                .andExpect(status().isOk());

        ArgumentCaptor<BusinessConfigUpdateRequest> pedido = ArgumentCaptor.forClass(BusinessConfigUpdateRequest.class);
        verify(businessConfigService).updateConfig(pedido.capture());
        assertThat(pedido.getValue().direccion()).isEqualTo("Güemes 456");
    }

    @Test
    void actualizarSinElCampoDireccionLePasaNullAlServicioParaQueConserveLaQueHabia() throws Exception {
        when(businessConfigService.updateConfig(any())).thenReturn(respuesta("40"));

        mockMvc.perform(put("/api/admin/business-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isOk());

        ArgumentCaptor<BusinessConfigUpdateRequest> pedido = ArgumentCaptor.forClass(BusinessConfigUpdateRequest.class);
        verify(businessConfigService).updateConfig(pedido.capture());
        assertThat(pedido.getValue().direccion()).isNull();
    }

    @Test
    void actualizarAceptaLaDireccionEnBlancoParaBorrarla() throws Exception {
        when(businessConfigService.updateConfig(any())).thenReturn(respuesta("40"));

        mockMvc.perform(put("/api/admin/business-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoConDireccion("\"   \"")))
                .andExpect(status().isOk());

        ArgumentCaptor<BusinessConfigUpdateRequest> pedido = ArgumentCaptor.forClass(BusinessConfigUpdateRequest.class);
        verify(businessConfigService).updateConfig(pedido.capture());
        assertThat(pedido.getValue().direccion()).isBlank();
    }

    @Test
    void actualizarAceptaUnaDireccionDeDoscientosCaracteres() throws Exception {
        when(businessConfigService.updateConfig(any())).thenReturn(respuesta("40"));

        mockMvc.perform(put("/api/admin/business-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoConDireccion("\"" + "a".repeat(200) + "\"")))
                .andExpect(status().isOk());
    }

    @Test
    void actualizarRechazaUnaDireccionDeMasDeDoscientosCaracteres() throws Exception {
        mockMvc.perform(put("/api/admin/business-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoConDireccion("\"" + "a".repeat(201) + "\"")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.direccion").exists());

        verify(businessConfigService, never()).updateConfig(any());
    }

    private static String cuerpoCon(String campo, String valorJson) {
        return VALID_BODY.replace("}", ", \"" + campo + "\": " + valorJson + "}");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"localidad, 100", "provincia, 100", "horarios, 300"})
    void actualizarAceptaElLargoMaximoDeLocalidadProvinciaYHorarios(String campo, int largo) throws Exception {
        when(businessConfigService.updateConfig(any())).thenReturn(respuesta("40"));

        mockMvc.perform(put("/api/admin/business-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoCon(campo, "\"" + "a".repeat(largo) + "\"")))
                .andExpect(status().isOk());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"localidad, 101", "provincia, 101", "horarios, 301"})
    void actualizarRechazaLocalidadProvinciaYHorariosDeMasLargo(String campo, int largo) throws Exception {
        mockMvc.perform(put("/api/admin/business-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoCon(campo, "\"" + "a".repeat(largo) + "\"")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors." + campo).exists());
    }
}
