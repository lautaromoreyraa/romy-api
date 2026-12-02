package com.catalogo.api.config;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class ConfiguracionDePedidos {

    @Bean(name = "ejecutorDeAvisos", destroyMethod = "shutdownNow")
    ExecutorService ejecutorDeAvisos() {
        return Executors.newSingleThreadExecutor(Thread.ofVirtual().name("avisos-de-pedidos").factory());
    }
}
