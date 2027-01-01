package com.catalogo.api.config;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Slf4j
@Configuration
@EnableScheduling
public class ConfiguracionDePedidos {

    @Bean(name = "ejecutorDeAvisos", destroyMethod = "shutdownNow")
    ExecutorService ejecutorDeAvisos() {
        return new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(100), Thread.ofVirtual().name("avisos-de-pedidos").factory(),
                (tarea, ejecutor) -> log.warn("Se descartó un aviso de Telegram porque la cola no admite más tareas"));
    }
}
