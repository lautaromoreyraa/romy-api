package com.catalogo.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.dto.request.LoginRequest;
import com.catalogo.api.dto.response.LoginResponse;
import com.catalogo.api.exception.DemasiadosIntentosException;
import com.catalogo.api.exception.VerificacionHumanaException;
import com.catalogo.api.service.adminAuth.AdminAuthService;
import com.catalogo.api.service.jwt.JwtService;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AdminAuthController.class)
@AutoConfigureMockMvc(addFilters = false)
class AdminAuthControllerTest {

    private static final String PEDIDO_VALIDO = """
            {"username":"admin","password":"correct-password","turnstileToken":"turnstile-token"}""";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminAuthService adminAuthService;

    @MockitoBean
    private JwtService jwtService;

    @Test
    void login_returns200WithToken_whenCredentialsAreValid() throws Exception {
        when(adminAuthService.login(any(), any()))
                .thenReturn(new LoginResponse("signed-token", Instant.parse("2026-01-01T00:00:00Z")));

        mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PEDIDO_VALIDO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("signed-token"))
                .andExpect(jsonPath("$.expiresAt").exists());
    }

    @Test
    void login_returns400_whenUsernameIsBlank() throws Exception {
        mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"","password":"correct-password","turnstileToken":"turnstile-token"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.username").exists());
    }

    @Test
    void login_returns401WithGenericMessage_whenCredentialsAreInvalid() throws Exception {
        when(adminAuthService.login(any(), any()))
                .thenThrow(new BadCredentialsException("Usuario o contraseña incorrectos"));

        mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"wrong-password","turnstileToken":"turnstile-token"}"""))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Usuario o contraseña incorrectos"));
    }

    @Test
    void sinTurnstileTokenResponde400ConElErrorEnEseCampo() throws Exception {
        mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"correct-password"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.turnstileToken").exists());

        verify(adminAuthService, never()).login(any(), any());
    }

    @Test
    void conTurnstileTokenVacioResponde400ConElErrorEnEseCampo() throws Exception {
        mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"correct-password","turnstileToken":""}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.turnstileToken").exists());

        verify(adminAuthService, never()).login(any(), any());
    }

    @Test
    void conTurnstileTokenDeMasDe2048CaracteresResponde400SinLlegarAlServicio() throws Exception {
        mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"correct-password","turnstileToken":"%s"}"""
                                .formatted("a".repeat(2049))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.turnstileToken").exists());

        verify(adminAuthService, never()).login(any(), any());
    }

    @Test
    void conTurnstileTokenDeExactamente2048CaracteresLlegaAlServicio() throws Exception {
        when(adminAuthService.login(any(), any()))
                .thenReturn(new LoginResponse("signed-token", Instant.parse("2026-01-01T00:00:00Z")));

        mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"correct-password","turnstileToken":"%s"}"""
                                .formatted("a".repeat(2048))))
                .andExpect(status().isOk());
    }

    @Test
    void conLaIpBloqueadaResponde429ConElMensajeDelSpec() throws Exception {
        when(adminAuthService.login(any(), any())).thenThrow(new DemasiadosIntentosException());

        mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PEDIDO_VALIDO))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value("Demasiados intentos. Probá de nuevo en 15 minutos."));
    }

    @Test
    void siTurnstileNoVerificaResponde403ConElMensajeDelSpec() throws Exception {
        when(adminAuthService.login(any(), any())).thenThrow(new VerificacionHumanaException());

        mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PEDIDO_VALIDO))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message")
                        .value("No pudimos verificar que seas una persona. Recargá la página y probá de nuevo."));
    }

    @Test
    void tomaLaIpDelEncabezadoCfConnectingIp() throws Exception {
        when(adminAuthService.login(any(), any()))
                .thenReturn(new LoginResponse("signed-token", Instant.parse("2026-01-01T00:00:00Z")));

        mockMvc.perform(post("/api/admin/login")
                        .header("CF-Connecting-IP", "203.0.113.7")
                        .with(pedido -> {
                            pedido.setRemoteAddr("10.0.0.1");
                            return pedido;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PEDIDO_VALIDO))
                .andExpect(status().isOk());

        verify(adminAuthService).login(any(), eq("203.0.113.7"));
    }

    @Test
    void sinCfConnectingIpTomaLaDireccionRemotaDelPedido() throws Exception {
        when(adminAuthService.login(any(), any()))
                .thenReturn(new LoginResponse("signed-token", Instant.parse("2026-01-01T00:00:00Z")));

        mockMvc.perform(post("/api/admin/login")
                        .with(pedido -> {
                            pedido.setRemoteAddr("198.51.100.23");
                            return pedido;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PEDIDO_VALIDO))
                .andExpect(status().isOk());

        verify(adminAuthService).login(any(), eq("198.51.100.23"));
    }

    @Test
    void pasaAlServicioElTurnstileTokenYElRecordarDelPedido() throws Exception {
        when(adminAuthService.login(any(), anyString()))
                .thenReturn(new LoginResponse("signed-token", Instant.parse("2026-01-01T00:00:00Z")));

        mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"correct-password",\
                                "turnstileToken":"turnstile-token","recordar":true}"""))
                .andExpect(status().isOk());

        ArgumentCaptor<LoginRequest> pedido = ArgumentCaptor.forClass(LoginRequest.class);
        verify(adminAuthService).login(pedido.capture(), anyString());
        assertThat(pedido.getValue().turnstileToken()).isEqualTo("turnstile-token");
        assertThat(pedido.getValue().recordar()).isTrue();
    }

    @Test
    void sinRecordarEnElPedidoIgualAceptaElLogin() throws Exception {
        when(adminAuthService.login(any(), anyString()))
                .thenReturn(new LoginResponse("signed-token", Instant.parse("2026-01-01T00:00:00Z")));

        mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PEDIDO_VALIDO))
                .andExpect(status().isOk());

        ArgumentCaptor<LoginRequest> pedido = ArgumentCaptor.forClass(LoginRequest.class);
        verify(adminAuthService).login(pedido.capture(), anyString());
        assertThat(pedido.getValue().recordar()).isNotEqualTo(Boolean.TRUE);
    }
}
