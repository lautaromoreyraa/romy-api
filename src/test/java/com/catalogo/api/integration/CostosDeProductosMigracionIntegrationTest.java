package com.catalogo.api.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.fixture.FixtureDeMysql;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.mysql.MySQLContainer;

@Import(FixtureDeMysql.class)
@SpringBootTest(properties = {
        "app.jwt.secret=integration-test-secret-key-at-least-32-bytes-long",
        "app.jwt.expiration-hours=8",
        "app.admin.username=admin",
        "app.admin.password-hash=$2a$10$1lBUFJewmbH3jPlhO7yFEuCRUTSGxf26k7CByJ4HqBvVA2GVdb/xu"
})
class CostosDeProductosMigracionIntegrationTest {

    @MockitoBean
    private VerificacionHumanaService verificacionHumana;

    @Autowired
    private MySQLContainer mysql;

    @Test
    void laV18CopiaElCostoDesdeArticuloDeProveedorDelMismoProveedorYCodigo() {
        String esquema = "migracion_v18_" + System.nanoTime();
        String raiz = "jdbc:mysql://" + mysql.getHost() + ":" + mysql.getMappedPort(3306) + "/";
        String parametros = "?useSSL=false&allowPublicKeyRetrieval=true";
        var admin = new JdbcTemplate(new DriverManagerDataSource(raiz + parametros, "root", mysql.getPassword()));
        admin.execute("CREATE DATABASE " + esquema);
        try {
            var datos = new DriverManagerDataSource(raiz + esquema + parametros, "root", mysql.getPassword());
            var sql = new JdbcTemplate(datos);
            Flyway.configure().dataSource(datos).target("17").load().migrate();
            sql.update("INSERT INTO category (name) VALUES ('Librería')");
            sql.update("INSERT INTO proveedor (id, nombre, creado_en) VALUES (2, 'Otro', UTC_TIMESTAMP(6))");
            sql.update("""
                    INSERT INTO articulo_de_proveedor (proveedor_id, codigo, descripcion, ean, precio_con_iva)
                    VALUES (1, 'ABC', 'Cuaderno A', '111', 120.50),
                           (2, 'ABC', 'Cuaderno B', '222', 250.00),
                           (1, 'XYZ', 'Regla', NULL, 80.00)
                    """);
            sql.update("""
                    INSERT INTO product (category_id, proveedor_id, name, code, price, display_order)
                    VALUES (1, 1, 'Producto A1', 'ABC', 200.00, 1),
                           (1, 2, 'Producto A2', 'ABC', 350.00, 2),
                           (1, 2, 'Producto X2', 'XYZ', 150.00, 3),
                           (1, 1, 'Manual', NULL, 50.00, 4),
                           (1, 1, 'Sin articulo', 'NO-ESTA', 90.00, 5)
                    """);

            Flyway.configure().dataSource(datos).target("18").load().migrate();

            Map<String, BigDecimal> costos = new LinkedHashMap<>();
            sql.query("SELECT name, costo FROM product ORDER BY display_order",
                    (RowCallbackHandler) rs -> costos.put(rs.getString("name"), rs.getBigDecimal("costo")));
            assertThat(costos.get("Producto A1")).isEqualByComparingTo("120.50");
            assertThat(costos.get("Producto A2")).isEqualByComparingTo("250.00");
            assertThat(costos.get("Producto X2")).isNull();
            assertThat(costos.get("Manual")).isNull();
            assertThat(costos.get("Sin articulo")).isNull();
        } finally {
            admin.execute("DROP DATABASE " + esquema);
        }
    }
}
