package com.catalogo.api.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

class VerificacionDelPrTest {

    private static final Path WORKFLOW = Path.of(".github", "workflows", "verificacion.yml");

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> pasosDe(String job) throws IOException {
        Map<String, Object> workflow = new Yaml().load(Files.readString(WORKFLOW));
        Map<String, Object> jobs = (Map<String, Object>) workflow.get("jobs");
        Map<String, Object> elJob = (Map<String, Object>) jobs.get(job);
        return (List<Map<String, Object>>) elJob.get("steps");
    }

    @Test
    void elAnalisisDeDependenciasNoEjecutaCodigoDelPrAntesDeTrivy() throws IOException {
        List<Map<String, Object>> pasos = pasosDe("dependencias");

        assertThat(pasos).as("el job de dependencias analiza el repo con Trivy y falla ante una vulnerabilidad alta")
                .anySatisfy(paso -> assertThat(String.valueOf(paso.get("run")))
                        .contains("sha256sum -c")
                        .contains("trivy fs")
                        .contains("--severity HIGH,CRITICAL")
                        .contains("--exit-code 1"));
        assertThat(pasos).as("ningún paso corre el wrapper del PR, que podría cambiar lo que analiza Trivy")
                .noneSatisfy(paso -> assertThat(String.valueOf(paso.get("run"))).contains("mvnw"));
    }
}
