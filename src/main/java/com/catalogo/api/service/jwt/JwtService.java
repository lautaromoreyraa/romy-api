package com.catalogo.api.service.jwt;

import io.jsonwebtoken.JwtException;

/**
 * Issues and validates the single kind of token this app has: a short-lived
 * admin session token. No roles/claims beyond the username -- there is
 * exactly one admin identity per deployment (see ADMIN_USERNAME).
 */
public interface JwtService {

    IssuedToken issueToken(String username);

    /**
     * @return the token's subject (the admin username) if the token's
     * signature is valid and it hasn't expired.
     * @throws JwtException for any invalid token: bad signature, malformed,
     * or expired (jjwt throws the more specific ExpiredJwtException, which
     * is itself a JwtException).
     */
    String validateAndGetSubject(String token);
}
