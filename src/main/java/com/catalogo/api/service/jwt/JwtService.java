package com.catalogo.api.service.jwt;

import io.jsonwebtoken.JwtException;

public interface JwtService {

    IssuedToken issueToken(String username, boolean recordar);

    String validateAndGetSubject(String token);
}
