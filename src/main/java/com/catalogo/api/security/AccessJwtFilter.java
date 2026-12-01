package com.catalogo.api.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Cloudflare Access as a second gate for the admin API, on top of our own
 * admin login.
 *
 * The panel lives on its own host behind Access. Access authenticates the
 * person at the edge and adds a signed JWT in the Cf-Access-Jwt-Assertion
 * header to every request that reaches the origin through that host; the
 * panel's /api calls go through the same host (a Vercel rewrite) so they
 * carry it too. Here that token is checked again against the team's JWKS,
 * issuer and the application's audience: a request that reaches the API
 * without passing Access -- straight to the API host, or from anywhere
 * else -- has no valid token.
 *
 * Only /api/admin/** is checked, login included, so the admin login can't be
 * brute-forced from outside the panel. The public catalog is untouched.
 *
 * Three modes (app.access.mode): off for local dev; report checks and logs
 * without blocking, to confirm the token really arrives before relying on it;
 * enforce answers 403 when it's missing or invalid. The header is read on its
 * own, never the CF_Authorization cookie: a cookie would ride along on a
 * cross-site request, this header doesn't.
 */
@Slf4j
@Component
public class AccessJwtFilter extends OncePerRequestFilter {

    static final String HEADER = "Cf-Access-Jwt-Assertion";

    enum Mode { OFF, REPORT, ENFORCE }

    private final Mode mode;
    private final JwtDecoder decoder;

    @Autowired
    public AccessJwtFilter(
            @Value("${app.access.mode:off}") String mode,
            @Value("${app.access.team-domain:}") String teamDomain,
            @Value("${app.access.audience:}") String audience) {
        this(Mode.valueOf(mode.trim().toUpperCase(Locale.ROOT)), buildDecoder(mode, teamDomain, audience));
    }

    AccessJwtFilter(Mode mode, JwtDecoder decoder) {
        this.mode = mode;
        this.decoder = decoder;
    }

    private static JwtDecoder buildDecoder(String mode, String teamDomain, String audience) {
        if ("off".equalsIgnoreCase(mode.trim())) {
            return null;
        }
        // Turning the check on without saying which team and app it is for
        // must fail at startup, not accept tokens from any Access application.
        if (teamDomain.isBlank() || audience.isBlank()) {
            throw new IllegalStateException(
                    "app.access.mode=" + mode + " needs ACCESS_TEAM_DOMAIN and ACCESS_AUDIENCE");
        }
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(teamDomain + "/cdn-cgi/access/certs").build();
        OAuth2TokenValidator<Jwt> issuer = JwtValidators.createDefaultWithIssuer(teamDomain);
        OAuth2TokenValidator<Jwt> aud = new JwtClaimValidator<List<String>>(
                "aud", values -> values != null && values.contains(audience));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(issuer, aud));
        return decoder;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // Preflights never carry the token (see SecurityConfig).
        return mode == Mode.OFF
                || HttpMethod.OPTIONS.matches(request.getMethod())
                || !request.getRequestURI().startsWith("/api/admin");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String problem = problemWith(request.getHeader(HEADER));

        if (problem == null) {
            if (mode == Mode.REPORT) {
                log.info("Access JWT ok on {} {}", request.getMethod(), request.getRequestURI());
            }
            filterChain.doFilter(request, response);
            return;
        }

        log.warn("Access JWT {} on {} {} (mode {})", problem, request.getMethod(), request.getRequestURI(), mode);
        if (mode == Mode.REPORT) {
            filterChain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"message\":\"Acceso denegado\"}");
    }

    /** Null when the token is valid; otherwise a short reason for the log. */
    private String problemWith(String token) {
        if (token == null || token.isBlank()) {
            return "missing";
        }
        try {
            decoder.decode(token);
            return null;
        } catch (JwtException ex) {
            return "invalid (" + ex.getMessage() + ")";
        }
    }
}
