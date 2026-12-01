package com.catalogo.api.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.catalogo.api.security.AccessJwtFilter.Mode;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

class AccessJwtFilterTest {

    private final JwtDecoder decoder = mock(JwtDecoder.class);
    private final FilterChain chain = mock(FilterChain.class);

    private MockHttpServletResponse run(Mode mode, String method, String path, String token) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        if (token != null) {
            request.addHeader(AccessJwtFilter.HEADER, token);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        new AccessJwtFilter(mode, decoder).doFilter(request, response, chain);
        return response;
    }

    @Test
    void enforceRejectsAdminRequestWithoutToken() throws Exception {
        MockHttpServletResponse response = run(Mode.ENFORCE, "GET", "/api/admin/products", null);

        assertThat(response.getStatus()).isEqualTo(403);
        verify(chain, never()).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void enforceRejectsAdminLoginWithInvalidToken() throws Exception {
        when(decoder.decode(anyString())).thenThrow(new BadJwtException("bad signature"));

        MockHttpServletResponse response = run(Mode.ENFORCE, "POST", "/api/admin/login", "forged");

        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    void enforceLetsThroughAValidToken() throws Exception {
        when(decoder.decode("good")).thenReturn(mock(Jwt.class));

        MockHttpServletResponse response = run(Mode.ENFORCE, "GET", "/api/admin/products", "good");

        assertThat(response.getStatus()).isEqualTo(200);
        verify(chain).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void reportNeverBlocks() throws Exception {
        MockHttpServletResponse response = run(Mode.REPORT, "GET", "/api/admin/products", null);

        assertThat(response.getStatus()).isEqualTo(200);
        verify(chain).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void publicCatalogIsNotChecked() throws Exception {
        MockHttpServletResponse response = run(Mode.ENFORCE, "GET", "/api/products", null);

        assertThat(response.getStatus()).isEqualTo(200);
        verify(decoder, never()).decode(anyString());
    }

    @Test
    void preflightIsNotChecked() throws Exception {
        MockHttpServletResponse response = run(Mode.ENFORCE, "OPTIONS", "/api/admin/login", null);

        assertThat(response.getStatus()).isEqualTo(200);
    }
}
