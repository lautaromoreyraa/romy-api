package com.catalogo.api.config;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ConfiguracionDeFotos {

    @Bean(name = "ejecutorDeFotos", destroyMethod = "shutdownNow")
    ExecutorService ejecutorDeFotos() {
        return Executors.newSingleThreadExecutor(Thread.ofVirtual().name("fotos-del-proveedor").factory());
    }
}
