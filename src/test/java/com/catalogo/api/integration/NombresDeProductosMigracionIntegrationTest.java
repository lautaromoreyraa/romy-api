package com.catalogo.api.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.fixture.FixtureDeMysql;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;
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
class NombresDeProductosMigracionIntegrationTest {

    @MockitoBean
    private VerificacionHumanaService verificacionHumana;

    @Autowired
    private MySQLContainer<?> mysql;

    @Test
    void laV14ArmonizaLosNombresDelProveedorYNoTocaLosEscritosAMano() throws Exception {
        String esquema = "migracion_v14_" + System.nanoTime();
        String raiz = "jdbc:mysql://" + mysql.getHost() + ":" + mysql.getMappedPort(3306);
        String parametros = "?useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=UTF-8";
        try (Connection conexion = DriverManager.getConnection(raiz + "/" + parametros, "root", mysql.getPassword());
                Statement sentencia = conexion.createStatement()) {
            sentencia.execute("CREATE DATABASE " + esquema + " CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
        }
        String url = raiz + "/" + esquema + parametros;

        try {
            Flyway.configure().dataSource(url, "root", mysql.getPassword())
                    .locations("classpath:db/migration").target("13").load().migrate();
            try (Connection conexion = DriverManager.getConnection(url, "root", mysql.getPassword());
                    Statement sentencia = conexion.createStatement()) {
                sentencia.execute("INSERT INTO category (name, display_order, active) VALUES ('Librería', 0, TRUE)");
                sentencia.execute("INSERT INTO product (category_id, code, name, price, active, display_order) "
                        + "SELECT id, '56585', 'BOLIGRAFO BIC AZUL', 1000.00, TRUE, 0 FROM category");
                sentencia.execute("INSERT INTO product (category_id, code, name, price, active, display_order) "
                        + "SELECT id, NULL, 'Lapicera BIC Cristal azul', 900.00, TRUE, 1 FROM category");
            }

            Flyway.configure().dataSource(url, "root", mysql.getPassword())
                    .locations("classpath:db/migration").target("14").load().migrate();

            Map<String, String> nombres = new LinkedHashMap<>();
            try (Connection conexion = DriverManager.getConnection(url, "root", mysql.getPassword());
                    Statement sentencia = conexion.createStatement();
                    ResultSet filas = sentencia.executeQuery("SELECT COALESCE(code, 'sin código'), name FROM product ORDER BY id")) {
                while (filas.next()) {
                    nombres.put(filas.getString(1), filas.getString(2));
                }
            }
            assertThat(nombres).containsExactly(
                    Map.entry("56585", "Bolígrafo BIC Azul"),
                    Map.entry("sin código", "Lapicera BIC Cristal azul"));
        } finally {
            try (Connection conexion = DriverManager.getConnection(raiz + "/" + parametros, "root", mysql.getPassword());
                    Statement sentencia = conexion.createStatement()) {
                sentencia.execute("DROP DATABASE " + esquema);
            }
        }
    }
}
