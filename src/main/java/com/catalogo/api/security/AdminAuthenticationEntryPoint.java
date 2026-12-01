package com.catalogo.api.security;

import com.catalogo.api.exception.ErrorResponse;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/**
 * Without this, a missing/invalid token on /api/admin/** would get Spring
 * Security's default 401 (an empty body or its own error page) instead of
 * this app's standard ErrorResponse shape. This runs at the filter level,
 * before any controller/RestControllerAdvice sees the request, so it has to
 * write the JSON itself rather than throwing and letting
 * GlobalExceptionHandler handle it.
 */
@Component
@RequiredArgsConstructor
public class AdminAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException authException)
            throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);

        ErrorResponse body = ErrorResponse.of(
                HttpStatus.UNAUTHORIZED.value(),
                "Unauthorized",
                "Falta autenticación o el token no es válido");

        // response.getWriter() would use the servlet container's default
        // charset (ISO-8859-1, per spec) unless setCharacterEncoding is
        // called first -- writing UTF-8 bytes directly to the output
        // stream sidesteps that footgun entirely instead of relying on
        // remembering the extra call. (ObjectMapper always encodes JSON as
        // UTF-8 via writeValueAsBytes.)
        response.getOutputStream().write(objectMapper.writeValueAsBytes(body));
    }
}
