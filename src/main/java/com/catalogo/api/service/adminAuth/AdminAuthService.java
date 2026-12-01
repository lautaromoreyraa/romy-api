package com.catalogo.api.service.adminAuth;

import com.catalogo.api.dto.request.LoginRequest;
import com.catalogo.api.dto.response.LoginResponse;
import org.springframework.security.authentication.BadCredentialsException;

/**
 * There is exactly one admin identity per deployment, configured entirely
 * via environment variables (ADMIN_USERNAME / ADMIN_PASSWORD_HASH) -- no
 * admin_user table, no self-registration. Cloning this template for another
 * business means setting different env vars on that deployment, not
 * touching this class or the schema.
 */
public interface AdminAuthService {

    /** @throws BadCredentialsException with a generic message whether the username or the password was wrong -- never which one. */
    LoginResponse login(LoginRequest request);
}
