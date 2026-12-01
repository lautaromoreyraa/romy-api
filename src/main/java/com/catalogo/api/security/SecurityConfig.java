package com.catalogo.api.security;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Auth model: stateless JWT via "Authorization: Bearer", not
 * cookie/session. Backend and frontend live on different origins (Railway /
 * Vercel), and a cross-site cookie needs SameSite=None + Secure, which is
 * fragile in local dev over plain HTTP. A Bearer header sidesteps that
 * entirely.
 *
 * CSRF is disabled deliberately, not by default: CSRF protects against a
 * malicious site making the browser send an *ambient* credential (a cookie)
 * without the user's intent. There is no ambient credential here -- the
 * token only travels because our own frontend code explicitly attaches it
 * to a header -- so CSRF doesn't apply to this scheme.
 *
 * Unlisted routes fail closed (denyAll), not open: an endpoint added later
 * and forgotten here should be unreachable, not silently public.
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final AccessJwtFilter accessJwtFilter;
    private final AdminAuthenticationEntryPoint authenticationEntryPoint;

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(authenticationEntryPoint))
                .authorizeHttpRequests(auth -> auth
                        // CORS preflight: the browser sends this without any
                        // Authorization header by design (that's the whole
                        // point of a preflight), so it can never satisfy
                        // .authenticated() or match a specific-method rule
                        // below. Without this line it falls through to
                        // denyAll(), the real request never leaves the
                        // browser, and every cross-origin call quietly
                        // fails -- curl never exercises this path, so it's
                        // invisible until a real browser hits it.
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        // Health probe for Railway and the container: no token, and
                        // show-details=never means it only answers UP or DOWN.
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/config").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/categories/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/products/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/admin/login").permitAll()
                        .requestMatchers("/api/admin/**").authenticated()
                        .anyRequest().denyAll())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                // Access goes first: without a valid Access token there's no
                // point in looking at our own admin token (see AccessJwtFilter).
                .addFilterBefore(accessJwtFilter, JwtAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
