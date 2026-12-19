package com.catalogo.api.fixture;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class FixtureDeMysql {

    @Bean
    @ServiceConnection
    public MySQLContainer<?> mysql() {
        return new MySQLContainer<>(DockerImageName.parse("mysql:9"))
                .withCommand("--default-time-zone=+00:00", "--character-set-server=utf8mb4",
                        "--log-bin-trust-function-creators=1");
    }
}
