package com.catalogo.api.service.adminAuth;

import com.catalogo.api.dto.request.LoginRequest;
import com.catalogo.api.dto.response.LoginResponse;

public interface AdminAuthService {

    LoginResponse login(LoginRequest request, String ip);
}
