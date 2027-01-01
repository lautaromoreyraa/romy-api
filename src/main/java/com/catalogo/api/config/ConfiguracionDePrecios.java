package com.catalogo.api.config;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ConfiguracionDePrecios {

    @Bean(name = "ejecutorDePrecios", destroyMethod = "shutdownNow")
    ExecutorService ejecutorDePrecios() {
        return Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("planilla-de-precios-", 0).factory());
    }
}
