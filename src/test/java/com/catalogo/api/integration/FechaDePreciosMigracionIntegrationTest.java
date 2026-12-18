package com.catalogo.api.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.fixture.FixtureDeMysql;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.MySQLContainer;

@Import(FixtureDeMysql.class)
@SpringBootTest(properties = {
        "app.jwt.secret=integration-test-secret-key-at-least-32-bytes-long",
        "app.jwt.expiration-hours=8",
        "app.admin.username=admin",
        "app.admin.password-hash=$2a$10$1lBUFJewmbH3jPlhO7yFEuCRUTSGxf26k7CByJ4HqBvVA2GVdb/xu"
})
class FechaDePreciosMigracionIntegrationTest {

    @MockitoBean
    private VerificacionHumanaService verificacionHumana;

    @Autowired
    private MySQLContainer<?> mysql;

    @Test
    void laV15TomaComoFechaDePreciosLaUltimaImportacionTerminada() throws Exception {
        Instant fecha = migrarConImportaciones("""
                ('TERMINADA', '2026-11-30 10:00:00', '2026-11-30 10:01:00'),
                ('TERMINADA', '2026-12-02 15:00:00', '2026-12-02 15:02:00'),
                ('FALLIDA', '2026-12-03 09:00:00', '2026-12-03 09:00:30'),
                ('EN_PROCESO', '2026-12-03 10:00:00', NULL)
                """);

        assertThat(fecha).isEqualTo(Instant.parse("2026-12-02T15:02:00Z"));
    }

    @Test
    void sinImportacionesTerminadasLaFechaDePreciosQuedaVacia() throws Exception {
        Instant fecha = migrarConImportaciones("('FALLIDA', '2026-12-03 09:00:00', '2026-12-03 09:00:30')");

        assertThat(fecha).isNull();
    }

    private Instant migrarConImportaciones(String filas) throws Exception {
        String esquema = "migracion_v15_" + System.nanoTime();
        String raiz = "jdbc:mysql://" + mysql.getHost() + ":" + mysql.getMappedPort(3306);
        String parametros = "?useSSL=false&allowPublicKeyRetrieval=true&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true";
        try (Connection conexion = DriverManager.getConnection(raiz + "/" + parametros, "root", mysql.getPassword());
                Statement sentencia = conexion.createStatement()) {
            sentencia.execute("CREATE DATABASE " + esquema);
        }
        String url = raiz + "/" + esquema + parametros;
        try {
            Flyway.configure().dataSource(url, "root", mysql.getPassword())
                    .locations("classpath:db/migration").target("14").load().migrate();
            try (Connection conexion = DriverManager.getConnection(url, "root", mysql.getPassword());
                    Statement sentencia = conexion.createStatement()) {
                sentencia.execute("INSERT INTO business_config (name, whatsapp_number, currency) VALUES ('Romy', '5493624632790', 'ARS')");
                sentencia.execute("INSERT INTO importacion_de_lista (estado, iniciada_en, terminada_en) VALUES " + filas);
            }

            Flyway.configure().dataSource(url, "root", mysql.getPassword())
                    .locations("classpath:db/migration").target("15").load().migrate();

            try (Connection conexion = DriverManager.getConnection(url, "root", mysql.getPassword());
                    Statement sentencia = conexion.createStatement();
                    ResultSet fila = sentencia.executeQuery("SELECT precios_actualizados_en FROM business_config")) {
                fila.next();
                Timestamp valor = fila.getTimestamp(1);
                return valor == null ? null : valor.toInstant();
            }
        } finally {
            try (Connection conexion = DriverManager.getConnection(raiz + "/" + parametros, "root", mysql.getPassword());
                    Statement sentencia = conexion.createStatement()) {
                sentencia.execute("DROP DATABASE " + esquema);
            }
        }
    }
}
