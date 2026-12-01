package com.catalogo.api.service.jwt.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.catalogo.api.service.jwt.IssuedToken;
import io.jsonwebtoken.JwtException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;

class JwtServiceImplTest {

    private static final String SECRET_A = "test-secret-key-at-least-32-bytes-long-aaaa";
    private static final String SECRET_B = "a-completely-different-test-secret-bbbbbbbb";
    private static final long HORAS = 8;
    private static final long DIAS_AL_RECORDAR = 30;

    @Test
    void issueToken_thenValidateAndGetSubject_roundTripsTheUsername() {
        JwtServiceImpl jwtService = new JwtServiceImpl(SECRET_A, HORAS, DIAS_AL_RECORDAR);

        IssuedToken issued = jwtService.issueToken("admin", false);

        assertThat(jwtService.validateAndGetSubject(issued.token())).isEqualTo("admin");
        assertThat(issued.expiresAt()).isAfter(Instant.now());
    }

    @Test
    void validateAndGetSubject_throwsJwtException_whenTokenIsExpired() {
        JwtServiceImpl shortLivedJwtService = new JwtServiceImpl(SECRET_A, 0, DIAS_AL_RECORDAR);
        String expiredToken = shortLivedJwtService.issueToken("admin", false).token();

        assertThatThrownBy(() -> shortLivedJwtService.validateAndGetSubject(expiredToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void validateAndGetSubject_throwsJwtException_whenSignedWithADifferentSecret() {
        JwtServiceImpl issuer = new JwtServiceImpl(SECRET_A, HORAS, DIAS_AL_RECORDAR);
        JwtServiceImpl validator = new JwtServiceImpl(SECRET_B, HORAS, DIAS_AL_RECORDAR);
        String token = issuer.issueToken("admin", false).token();

        assertThatThrownBy(() -> validator.validateAndGetSubject(token))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void validateAndGetSubject_throwsJwtException_whenTokenIsMalformed() {
        JwtServiceImpl jwtService = new JwtServiceImpl(SECRET_A, HORAS, DIAS_AL_RECORDAR);

        assertThatThrownBy(() -> jwtService.validateAndGetSubject("not-a-real-token"))
                .isInstanceOf(JwtException.class);
    }

    private static void venceEntre(IssuedToken issued, Instant antes, Instant despues, Duration vigencia) {
        assertThat(issued.expiresAt())
                .isBetween(antes.plus(vigencia).truncatedTo(ChronoUnit.SECONDS), despues.plus(vigencia));
    }

    @Test
    void sinRecordarElTokenVenceALasOchoHoras() {
        JwtServiceImpl jwtService = new JwtServiceImpl(SECRET_A, HORAS, DIAS_AL_RECORDAR);

        Instant antes = Instant.now();
        IssuedToken issued = jwtService.issueToken("admin", false);
        Instant despues = Instant.now();

        venceEntre(issued, antes, despues, Duration.ofHours(8));
    }

    @Test
    void conRecordarElTokenVenceALosTreintaDias() {
        JwtServiceImpl jwtService = new JwtServiceImpl(SECRET_A, HORAS, DIAS_AL_RECORDAR);

        Instant antes = Instant.now();
        IssuedToken issued = jwtService.issueToken("admin", true);
        Instant despues = Instant.now();

        venceEntre(issued, antes, despues, Duration.ofDays(30));
    }

    @Test
    void conRecordarLosDiasSalenDeLaConfiguracionYNoDeLasHoras() {
        JwtServiceImpl jwtService = new JwtServiceImpl(SECRET_A, HORAS, 7);

        Instant antes = Instant.now();
        IssuedToken issued = jwtService.issueToken("admin", true);
        Instant despues = Instant.now();

        venceEntre(issued, antes, despues, Duration.ofDays(7));
    }

    @Test
    void unTokenRecordadoSigueSiendoValidoYLlevaElUsuario() {
        JwtServiceImpl jwtService = new JwtServiceImpl(SECRET_A, HORAS, DIAS_AL_RECORDAR);

        IssuedToken issued = jwtService.issueToken("admin", true);

        assertThat(jwtService.validateAndGetSubject(issued.token())).isEqualTo("admin");
    }
}
