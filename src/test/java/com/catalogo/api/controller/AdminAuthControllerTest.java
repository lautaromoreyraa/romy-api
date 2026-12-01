package com.catalogo.api.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.dto.response.LoginResponse;
import com.catalogo.api.service.adminAuth.AdminAuthService;
import com.catalogo.api.service.jwt.JwtService;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * addFilters = false: this test is about the controller + validation +
 * GlobalExceptionHandler wiring, not the real security filter chain --
 * that's covered separately by AdminSecurityIntegrationTest.
 */
@WebMvcTest(AdminAuthController.class)
@AutoConfigureMockMvc(addFilters = false)
class AdminAuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminAuthService adminAuthService;

    // JwtAuthenticationFilter is still a registered Filter bean even with
    // addFilters = false (that flag only skips running it, not creating
    // it), and it depends on JwtService.
    @MockitoBean
    private JwtService jwtService;

    @Test
    void login_returns200WithToken_whenCredentialsAreValid() throws Exception {
        when(adminAuthService.login(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new LoginResponse("signed-token", Instant.parse("2026-01-01T00:00:00Z")));

        mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"correct-password"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("signed-token"));
    }

    @Test
    void login_returns400_whenUsernameIsBlank() throws Exception {
        mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"","password":"correct-password"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.username").exists());
    }

    @Test
    void login_returns401WithGenericMessage_whenCredentialsAreInvalid() throws Exception {
        when(adminAuthService.login(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new BadCredentialsException("Usuario o contraseña incorrectos"));

        mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"wrong-password"}"""))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Usuario o contraseña incorrectos"));
    }
}
