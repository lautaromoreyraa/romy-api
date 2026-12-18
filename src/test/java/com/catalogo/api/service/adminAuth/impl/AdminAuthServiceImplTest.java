package com.catalogo.api.service.adminAuth.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.catalogo.api.dto.request.LoginRequest;
import com.catalogo.api.dto.response.LoginResponse;
import com.catalogo.api.exception.DemasiadosIntentosException;
import com.catalogo.api.exception.VerificacionHumanaException;
import com.catalogo.api.service.adminAuth.LimiteDeIntentosService;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
import com.catalogo.api.service.jwt.IssuedToken;
import com.catalogo.api.service.jwt.JwtService;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AdminAuthServiceImplTest {

    private static final String ADMIN_USERNAME = "admin";
    private static final String ADMIN_PASSWORD_HASH = "hashed-password";
    private static final String IP = "203.0.113.7";
    private static final String TURNSTILE_TOKEN = "turnstile-token";

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @Mock
    private LimiteDeIntentosService limiteDeIntentos;

    @Mock
    private VerificacionHumanaService verificacionHumana;

    private AdminAuthServiceImpl adminAuthService;

    @BeforeEach
    void setUp() {
        adminAuthService = new AdminAuthServiceImpl(
                passwordEncoder, jwtService, limiteDeIntentos, verificacionHumana, ADMIN_USERNAME, ADMIN_PASSWORD_HASH);
    }

    private static LoginRequest pedido(String username, String password, Boolean recordar) {
        return new LoginRequest(username, password, TURNSTILE_TOKEN, recordar);
    }

    private void conClaveCorrecta() {
        when(passwordEncoder.matches("correct-password", ADMIN_PASSWORD_HASH)).thenReturn(true);
    }

    @Test
    void login_returnsIssuedToken_whenUsernameAndPasswordAreCorrect() {
        conClaveCorrecta();
        Instant expiresAt = Instant.now().plusSeconds(3600);
        when(jwtService.issueToken(ADMIN_USERNAME, false)).thenReturn(new IssuedToken("signed-token", expiresAt));

        LoginResponse response = adminAuthService.login(pedido(ADMIN_USERNAME, "correct-password", false), IP);

        assertThat(response.token()).isEqualTo("signed-token");
        assertThat(response.expiresAt()).isEqualTo(expiresAt);
    }

    @Test
    void login_throwsBadCredentials_whenUsernameIsWrong() {
        when(passwordEncoder.matches(any(), any())).thenReturn(true);

        assertThatThrownBy(() -> adminAuthService.login(pedido("not-admin", "correct-password", false), IP))
                .isInstanceOf(BadCredentialsException.class);
        verify(passwordEncoder).matches(eq("correct-password"), eq(ADMIN_PASSWORD_HASH));
    }

    @Test
    void login_throwsBadCredentials_whenPasswordIsWrong() {
        when(passwordEncoder.matches("wrong-password", ADMIN_PASSWORD_HASH)).thenReturn(false);

        assertThatThrownBy(() -> adminAuthService.login(pedido(ADMIN_USERNAME, "wrong-password", false), IP))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void login_neverRevealsWhichFieldWasWrong() {
        when(passwordEncoder.matches(any(), any())).thenReturn(false);

        assertThatThrownBy(() -> adminAuthService.login(pedido("not-admin", "wrong-password", false), IP))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Usuario o contraseña incorrectos");
    }

    @Test
    void conLaIpBloqueadaRechazaAunqueLaClaveSeaCorrectaSinMirarTurnstileNiLaClave() {
        doThrow(DemasiadosIntentosException.class).when(limiteDeIntentos).exigirNoBloqueada(IP);

        assertThatThrownBy(() -> adminAuthService.login(pedido(ADMIN_USERNAME, "correct-password", false), IP))
                .isInstanceOf(DemasiadosIntentosException.class);

        verifyNoInteractions(verificacionHumana, passwordEncoder, jwtService);
        verify(limiteDeIntentos, never()).registrarFallo(anyString());
        verify(limiteDeIntentos, never()).registrarExito(anyString());
    }

    @Test
    void compruebaPrimeroElBloqueoDespuesTurnstileYRecienAlFinalLaClave() {
        conClaveCorrecta();
        when(jwtService.issueToken(ADMIN_USERNAME, false))
                .thenReturn(new IssuedToken("signed-token", Instant.now().plusSeconds(3600)));

        adminAuthService.login(pedido(ADMIN_USERNAME, "correct-password", false), IP);

        InOrder orden = inOrder(limiteDeIntentos, verificacionHumana, passwordEncoder);
        orden.verify(limiteDeIntentos).exigirNoBloqueada(IP);
        orden.verify(verificacionHumana).verificar(TURNSTILE_TOKEN, IP);
        orden.verify(passwordEncoder).matches("correct-password", ADMIN_PASSWORD_HASH);
    }

    @Test
    void siTurnstileFallaRechazaSinMirarLaClave() {
        doThrow(VerificacionHumanaException.class).when(verificacionHumana).verificar(TURNSTILE_TOKEN, IP);

        assertThatThrownBy(() -> adminAuthService.login(pedido(ADMIN_USERNAME, "correct-password", false), IP))
                .isInstanceOf(VerificacionHumanaException.class);

        verifyNoInteractions(passwordEncoder, jwtService);
    }

    @Test
    void unFalloDeTurnstileNoSumaUnFalloALaIp() {
        doThrow(VerificacionHumanaException.class).when(verificacionHumana).verificar(TURNSTILE_TOKEN, IP);

        assertThatThrownBy(() -> adminAuthService.login(pedido(ADMIN_USERNAME, "wrong-password", false), IP))
                .isInstanceOf(VerificacionHumanaException.class);

        verify(limiteDeIntentos, never()).registrarFallo(anyString());
        verify(limiteDeIntentos, never()).registrarExito(anyString());
    }

    @Test
    void unaClaveIncorrectaSumaUnFalloALaIpDelCliente() {
        when(passwordEncoder.matches("wrong-password", ADMIN_PASSWORD_HASH)).thenReturn(false);

        assertThatThrownBy(() -> adminAuthService.login(pedido(ADMIN_USERNAME, "wrong-password", false), IP))
                .isInstanceOf(BadCredentialsException.class);

        verify(limiteDeIntentos).registrarFallo(IP);
        verify(limiteDeIntentos, never()).registrarExito(anyString());
    }

    @Test
    void unUsuarioIncorrectoSumaUnFalloALaIpDelCliente() {
        when(passwordEncoder.matches(any(), any())).thenReturn(true);

        assertThatThrownBy(() -> adminAuthService.login(pedido("not-admin", "correct-password", false), IP))
                .isInstanceOf(BadCredentialsException.class);

        verify(limiteDeIntentos).registrarFallo(IP);
        verify(limiteDeIntentos, never()).registrarExito(anyString());
    }

    @Test
    void unLoginCorrectoRegistraElExitoDeLaIpYNoSumaFallo() {
        conClaveCorrecta();
        when(jwtService.issueToken(ADMIN_USERNAME, false))
                .thenReturn(new IssuedToken("signed-token", Instant.now().plusSeconds(3600)));

        adminAuthService.login(pedido(ADMIN_USERNAME, "correct-password", false), IP);

        verify(limiteDeIntentos).registrarExito(IP);
        verify(limiteDeIntentos, never()).registrarFallo(anyString());
    }

    @Test
    void conRecordarActivadoPideAlJwtServiceUnTokenRecordado() {
        conClaveCorrecta();
        when(jwtService.issueToken(anyString(), anyBoolean()))
                .thenReturn(new IssuedToken("signed-token", Instant.now().plusSeconds(3600)));

        adminAuthService.login(pedido(ADMIN_USERNAME, "correct-password", true), IP);

        verify(jwtService).issueToken(ADMIN_USERNAME, true);
    }

    @Test
    void conRecordarApagadoPideAlJwtServiceUnTokenComun() {
        conClaveCorrecta();
        when(jwtService.issueToken(ADMIN_USERNAME, false))
                .thenReturn(new IssuedToken("signed-token", Instant.now().plusSeconds(3600)));

        adminAuthService.login(pedido(ADMIN_USERNAME, "correct-password", false), IP);

        verify(jwtService).issueToken(ADMIN_USERNAME, false);
        verify(jwtService, never()).issueToken(anyString(), eq(true));
    }

    @Test
    void sinRecordarEnElPedidoSeTomaComoApagado() {
        conClaveCorrecta();
        when(jwtService.issueToken(anyString(), anyBoolean()))
                .thenReturn(new IssuedToken("signed-token", Instant.now().plusSeconds(3600)));

        adminAuthService.login(pedido(ADMIN_USERNAME, "correct-password", null), IP);

        verify(jwtService).issueToken(ADMIN_USERNAME, false);
    }
}
