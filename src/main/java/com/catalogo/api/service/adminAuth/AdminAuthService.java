package com.catalogo.api.service.adminAuth;

import com.catalogo.api.dto.request.LoginRequest;
import com.catalogo.api.dto.response.LoginResponse;
import org.springframework.security.authentication.BadCredentialsException;

public interface AdminAuthService {

    LoginResponse login(LoginRequest request);
}
