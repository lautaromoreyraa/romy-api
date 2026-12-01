package com.catalogo.api.service.adminAuth.impl;

import com.catalogo.api.dto.request.LoginRequest;
import com.catalogo.api.dto.response.LoginResponse;
import com.catalogo.api.service.adminAuth.AdminAuthService;
import com.catalogo.api.service.jwt.IssuedToken;
import com.catalogo.api.service.jwt.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AdminAuthServiceImpl implements AdminAuthService {

    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final String adminUsername;
    private final String adminPasswordHash;

    public AdminAuthServiceImpl(
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            @Value("${app.admin.username}") String adminUsername,
            @Value("${app.admin.password-hash}") String adminPasswordHash) {
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.adminUsername = adminUsername;
        this.adminPasswordHash = adminPasswordHash;
    }

    @Override
    public LoginResponse login(LoginRequest request) {
        boolean usernameMatches = adminUsername.equals(request.username());
        // Always run the bcrypt comparison, even when the username already
        // failed, so a wrong-username request takes roughly the same time
        // as a wrong-password one -- and the error message never says which
        // field was wrong.
        boolean passwordMatches = passwordEncoder.matches(request.password(), adminPasswordHash);

        if (!usernameMatches || !passwordMatches) {
            throw new BadCredentialsException("Usuario o contraseña incorrectos");
        }

        IssuedToken issued = jwtService.issueToken(adminUsername);
        return new LoginResponse(issued.token(), issued.expiresAt());
    }
}
