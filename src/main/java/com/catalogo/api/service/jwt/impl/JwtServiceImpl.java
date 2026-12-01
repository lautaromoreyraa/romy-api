package com.catalogo.api.service.jwt.impl;

import com.catalogo.api.service.jwt.IssuedToken;
import com.catalogo.api.service.jwt.JwtService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtServiceImpl implements JwtService {

    private final SecretKey signingKey;
    private final Duration expiration;
    private final Duration expiracionAlRecordar;

    public JwtServiceImpl(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration-hours}") long expirationHours,
            @Value("${app.jwt.dias-al-recordar}") long diasAlRecordar) {
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expiration = Duration.ofHours(expirationHours);
        this.expiracionAlRecordar = Duration.ofDays(diasAlRecordar);
    }

    @Override
    public IssuedToken issueToken(String username, boolean recordar) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(recordar ? expiracionAlRecordar : expiration);

        String token = Jwts.builder()
                .subject(username)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey)
                .compact();

        return new IssuedToken(token, expiresAt);
    }

    @Override
    public String validateAndGetSubject(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload()
                .getSubject();
    }
}
