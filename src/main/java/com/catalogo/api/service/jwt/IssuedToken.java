package com.catalogo.api.service.jwt;

import java.time.Instant;

public record IssuedToken(String token, Instant expiresAt) {
}
