package com.catalogo.api.config;

import java.net.URI;
import java.util.Arrays;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private static final String PREFIJO_PANEL = "administracion.";

    @Value("${app.cors.allowed-origins}")
    private String allowedOrigins;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        String[] todos = Arrays.stream(allowedOrigins.split(","))
                .map(String::strip)
                .filter(origen -> !origen.isEmpty())
                .toArray(String[]::new);
        String[] delPanel = Arrays.stream(todos)
                .filter(CorsConfig::esOrigenDelPanel)
                .toArray(String[]::new);

        registry.addMapping("/api/admin/**")
                .allowedOrigins(delPanel)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS")
                .allowedHeaders("*");

        registry.addMapping("/api/**")
                .allowedOrigins(todos)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS")
                .allowedHeaders("*");
    }

    private static boolean esOrigenDelPanel(String origen) {
        try {
            String host = URI.create(origen).getHost();
            return host != null && host.toLowerCase(Locale.ROOT).startsWith(PREFIJO_PANEL);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
