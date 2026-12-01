package com.catalogo.api.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.dto.response.BusinessConfigResponse;
import com.catalogo.api.service.businessConfig.BusinessConfigService;
import com.catalogo.api.service.jwt.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * addFilters = false -- see AdminAuthControllerTest for why. This class is
 * specifically about proving the validation rules from
 * BusinessConfigUpdateRequest actually reject malformed data before it
 * would reach the service/database.
 */
@WebMvcTest(AdminBusinessConfigController.class)
@AutoConfigureMockMvc(addFilters = false)
class AdminBusinessConfigControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BusinessConfigService businessConfigService;

    // See AdminAuthControllerTest for why this needs mocking even with addFilters = false.
    @MockitoBean
    private JwtService jwtService;

    private static final String VALID_BODY = """
            {
              "name": "Tano",
              "logoUrl": "https://res.cloudinary.com/demo/logo.png",
              "whatsappNumber": "5493624123456",
              "currency": "ARS"
            }""";

    @Test
    void updateConfig_returns200_whenPayloadIsValid() throws Exception {
        when(businessConfigService.updateConfig(any())).thenReturn(new BusinessConfigResponse(
                "Tano", "https://res.cloudinary.com/demo/logo.png", "5493624123456", "ARS"));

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
    void updateConfig_returns400_whenCurrencyIsNotThreeUppercaseLetters() throws Exception {
        String body = VALID_BODY.replace("\"ARS\"", "\"ars\"");

        mockMvc.perform(put("/api/admin/business-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.currency").exists());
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
}
