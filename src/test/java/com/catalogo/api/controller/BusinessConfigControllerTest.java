package com.catalogo.api.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.dto.response.BusinessConfigResponse;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.service.businessConfig.BusinessConfigService;
import com.catalogo.api.service.jwt.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

// addFilters = false: this endpoint is public (see SecurityConfig), but
// @WebMvcTest doesn't load SecurityConfig itself (not a controller/filter
// bean), so without this it would fall back to Spring Boot's own
// deny-by-default security and every request here would 401. The real
// public-vs-authenticated rules are exercised in AdminSecurityIntegrationTest.
@WebMvcTest(BusinessConfigController.class)
@AutoConfigureMockMvc(addFilters = false)
class BusinessConfigControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BusinessConfigService businessConfigService;

    // JwtAuthenticationFilter is a registered Filter bean, so @WebMvcTest
    // picks it up even though this test doesn't exercise it -- it just
    // needs to be constructible. See AdminSecurityIntegrationTest for the
    // real filter chain behavior.
    @MockitoBean
    private JwtService jwtService;

    @Test
    void getConfig_returns200WithBody_whenConfigExists() throws Exception {
        when(businessConfigService.getConfig()).thenReturn(new BusinessConfigResponse(
                "Tano", "https://res.cloudinary.com/demo/tano-logo.png", "5493624123456", "ARS"));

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
}
