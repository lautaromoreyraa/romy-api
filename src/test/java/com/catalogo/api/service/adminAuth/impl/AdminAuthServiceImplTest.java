package com.catalogo.api.service.adminAuth.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.catalogo.api.dto.request.LoginRequest;
import com.catalogo.api.dto.response.LoginResponse;
import com.catalogo.api.service.jwt.IssuedToken;
import com.catalogo.api.service.jwt.JwtService;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AdminAuthServiceImplTest {

    private static final String ADMIN_USERNAME = "admin";
    private static final String ADMIN_PASSWORD_HASH = "hashed-password";

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    private AdminAuthServiceImpl adminAuthService;

    @BeforeEach
    void setUp() {
        adminAuthService = new AdminAuthServiceImpl(passwordEncoder, jwtService, ADMIN_USERNAME, ADMIN_PASSWORD_HASH);
    }

    @Test
    void login_returnsIssuedToken_whenUsernameAndPasswordAreCorrect() {
        when(passwordEncoder.matches("correct-password", ADMIN_PASSWORD_HASH)).thenReturn(true);
        Instant expiresAt = Instant.now().plusSeconds(3600);
        when(jwtService.issueToken(ADMIN_USERNAME)).thenReturn(new IssuedToken("signed-token", expiresAt));

        LoginResponse response = adminAuthService.login(new LoginRequest(ADMIN_USERNAME, "correct-password"));

        assertThat(response.token()).isEqualTo("signed-token");
        assertThat(response.expiresAt()).isEqualTo(expiresAt);
    }

    @Test
    void login_throwsBadCredentials_whenUsernameIsWrong() {
        // Runs regardless of the username, on purpose -- see AdminAuthServiceImpl.
        when(passwordEncoder.matches(any(), any())).thenReturn(true);

        assertThatThrownBy(() -> adminAuthService.login(new LoginRequest("not-admin", "correct-password")))
                .isInstanceOf(BadCredentialsException.class);
        verify(passwordEncoder).matches(eq("correct-password"), eq(ADMIN_PASSWORD_HASH));
    }

    @Test
    void login_throwsBadCredentials_whenPasswordIsWrong() {
        when(passwordEncoder.matches("wrong-password", ADMIN_PASSWORD_HASH)).thenReturn(false);

        assertThatThrownBy(() -> adminAuthService.login(new LoginRequest(ADMIN_USERNAME, "wrong-password")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void login_neverRevealsWhichFieldWasWrong() {
        when(passwordEncoder.matches(any(), any())).thenReturn(false);

        assertThatThrownBy(() -> adminAuthService.login(new LoginRequest("not-admin", "wrong-password")))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Usuario o contraseña incorrectos");
    }
}
