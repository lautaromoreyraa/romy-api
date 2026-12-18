package com.catalogo.api.config;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ConfiguracionDeListas {

    @Bean(name = "ejecutorDeListas", destroyMethod = "shutdownNow")
    ExecutorService ejecutorDeListas() {
        return Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("lista-del-proveedor-", 0).factory());
    }
}
