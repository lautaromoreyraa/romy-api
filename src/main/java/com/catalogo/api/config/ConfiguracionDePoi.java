package com.catalogo.api.config;

import jakarta.annotation.PostConstruct;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ConfiguracionDePoi {

    @PostConstruct
    public void configurar() {
        ZipSecureFile.setMinInflateRatio(0.05);
        ZipSecureFile.setMaxEntrySize(20L * 1024 * 1024);
    }
}
