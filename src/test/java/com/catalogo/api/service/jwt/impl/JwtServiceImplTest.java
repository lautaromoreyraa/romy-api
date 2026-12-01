package com.catalogo.api.service.jwt.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.catalogo.api.service.jwt.IssuedToken;
import io.jsonwebtoken.JwtException;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class JwtServiceImplTest {

    // >= 32 bytes so HS256 (Keys.hmacShaKeyFor) doesn't reject it as too weak.
    private static final String SECRET_A = "test-secret-key-at-least-32-bytes-long-aaaa";
    private static final String SECRET_B = "a-completely-different-test-secret-bbbbbbbb";

    @Test
    void issueToken_thenValidateAndGetSubject_roundTripsTheUsername() {
        JwtServiceImpl jwtService = new JwtServiceImpl(SECRET_A, 8);

        IssuedToken issued = jwtService.issueToken("admin");

        assertThat(jwtService.validateAndGetSubject(issued.token())).isEqualTo("admin");
        assertThat(issued.expiresAt()).isAfter(Instant.now());
    }

    @Test
    void validateAndGetSubject_throwsJwtException_whenTokenIsExpired() {
        // 0-hour expiration: by the time validateAndGetSubject runs, exp <= now.
        JwtServiceImpl shortLivedJwtService = new JwtServiceImpl(SECRET_A, 0);
        String expiredToken = shortLivedJwtService.issueToken("admin").token();

        assertThatThrownBy(() -> shortLivedJwtService.validateAndGetSubject(expiredToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void validateAndGetSubject_throwsJwtException_whenSignedWithADifferentSecret() {
        JwtServiceImpl issuer = new JwtServiceImpl(SECRET_A, 8);
        JwtServiceImpl validator = new JwtServiceImpl(SECRET_B, 8);
        String token = issuer.issueToken("admin").token();

        assertThatThrownBy(() -> validator.validateAndGetSubject(token))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void validateAndGetSubject_throwsJwtException_whenTokenIsMalformed() {
        JwtServiceImpl jwtService = new JwtServiceImpl(SECRET_A, 8);

        assertThatThrownBy(() -> jwtService.validateAndGetSubject("not-a-real-token"))
                .isInstanceOf(JwtException.class);
    }
}
