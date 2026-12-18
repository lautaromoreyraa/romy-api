package com.catalogo.api.service.adminAuth.impl;

import com.catalogo.api.dto.request.LoginRequest;
import com.catalogo.api.dto.response.LoginResponse;
import com.catalogo.api.service.adminAuth.AdminAuthService;
import com.catalogo.api.service.adminAuth.LimiteDeIntentosService;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
import com.catalogo.api.service.jwt.IssuedToken;
import com.catalogo.api.service.jwt.JwtService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AdminAuthServiceImpl implements AdminAuthService {

    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LimiteDeIntentosService limiteDeIntentos;
    private final VerificacionHumanaService verificacionHumana;
    private final String adminUsername;
    private final String adminPasswordHash;

    public AdminAuthServiceImpl(
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            LimiteDeIntentosService limiteDeIntentos,
            VerificacionHumanaService verificacionHumana,
            @Value("${app.admin.username}") String adminUsername,
            @Value("${app.admin.password-hash}") String adminPasswordHash) {
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.limiteDeIntentos = limiteDeIntentos;
        this.verificacionHumana = verificacionHumana;
        this.adminUsername = adminUsername;
        this.adminPasswordHash = adminPasswordHash;
    }

    @Override
    public LoginResponse login(LoginRequest request, String ip) {
        limiteDeIntentos.exigirNoBloqueada(ip);
        verificacionHumana.verificar(request.turnstileToken(), ip);

        boolean usernameMatches = MessageDigest.isEqual(
                adminUsername.getBytes(StandardCharsets.UTF_8),
                request.username().getBytes(StandardCharsets.UTF_8));
        boolean passwordMatches = passwordEncoder.matches(request.password(), adminPasswordHash);

        if (!usernameMatches || !passwordMatches) {
            limiteDeIntentos.registrarFallo(ip);
            throw new BadCredentialsException("Usuario o contraseña incorrectos");
        }

        limiteDeIntentos.registrarExito(ip);
        IssuedToken issued = jwtService.issueToken(adminUsername, request.recordarDispositivo());
        return new LoginResponse(issued.token(), issued.expiresAt());
    }
}
