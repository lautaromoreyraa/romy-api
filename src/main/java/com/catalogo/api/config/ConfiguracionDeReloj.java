package com.catalogo.api.config;

import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(PropiedadesDePlanillaDePrecios.class)
public class ConfiguracionDeReloj {

    @Bean
    public Clock reloj() {
        return Clock.systemUTC();
    }
}
