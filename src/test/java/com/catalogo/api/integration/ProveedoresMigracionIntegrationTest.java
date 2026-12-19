package com.catalogo.api.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.catalogo.api.fixture.FixtureDeMysql;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.mysql.MySQLContainer;

@Import(FixtureDeMysql.class)
@SpringBootTest(properties = {
        "app.jwt.secret=integration-test-secret-key-at-least-32-bytes-long",
        "app.jwt.expiration-hours=8",
        "app.admin.username=admin",
        "app.admin.password-hash=$2a$10$1lBUFJewmbH3jPlhO7yFEuCRUTSGxf26k7CByJ4HqBvVA2GVdb/xu"
})
class ProveedoresMigracionIntegrationTest {

    @MockitoBean
    private VerificacionHumanaService verificacionHumana;

    @Autowired
    private MySQLContainer mysql;

    @Test
    void laV17ConservaElCatalogoYAsociaLosDatosDeLaV16AlPrincipal() {
        String esquema = "migracion_v17_" + System.nanoTime();
        String raiz = "jdbc:mysql://" + mysql.getHost() + ":" + mysql.getMappedPort(3306) + "/";
        String parametros = "?useSSL=false&allowPublicKeyRetrieval=true";
        var admin = new JdbcTemplate(new DriverManagerDataSource(raiz + parametros, "root", mysql.getPassword()));
        admin.execute("CREATE DATABASE " + esquema);
        try {
            var datos = new DriverManagerDataSource(raiz + esquema + parametros, "root", mysql.getPassword());
            var sql = new JdbcTemplate(datos);
            Flyway.configure().dataSource(datos).target("16").load().migrate();
            sql.update("INSERT INTO category (name) VALUES ('Libros')");
            sql.update("""
                    INSERT INTO product (category_id,name,code,price,image_url,display_order)
                    VALUES (1,'Libro','ABC',123.45,'https://foto.test/1',8),
                           (1,'Manual',NULL,32.10,'https://foto.test/2',3)
                    """);
            sql.update("INSERT INTO articulo_de_proveedor VALUES ('ABC','Libro','123',90.50)");
            sql.update("INSERT INTO importacion_de_lista (estado,iniciada_en) VALUES ('TERMINADA',NOW())");
            sql.update("UPDATE product SET updated_at='2019-02-10 11:12:13'");
            String productos = "SELECT id,name,code,price,image_url,display_order,updated_at FROM product ORDER BY display_order";
            var antes = sql.queryForList(productos);

            Flyway.configure().dataSource(datos).target("17").load().migrate();

            assertThat(sql.queryForList(productos)).isEqualTo(antes);
            assertThat(sql.queryForList("SELECT proveedor_id FROM product ORDER BY id", Long.class))
                    .containsExactly(1L, 1L);
            assertThat(sql.queryForObject("SELECT proveedor_id FROM importacion_de_lista", Long.class)).isOne();
            assertThat(sql.queryForObject("""
                    SELECT id FROM articulo_de_proveedor WHERE proveedor_id=1 AND codigo='ABC'
                    AND descripcion='Libro' AND ean='123' AND precio_con_iva=90.50
                    """, Long.class)).isPositive();
            assertThat(sql.queryForObject("""
                    SELECT nombre FROM proveedor WHERE id=1 AND creado_en IS NOT NULL
                    AND url_de_planilla IS NULL AND url_de_fotos='https://efrenlopezonline.com.ar/Images/Productos/L/'
                    """, String.class)).isEqualTo("Proveedor principal");
            comprobarRestricciones(sql);
        } finally {
            admin.execute("DROP DATABASE " + esquema);
        }
    }

    private void comprobarRestricciones(JdbcTemplate sql) {
        assertThat(sql.queryForList("""
                SELECT column_name FROM information_schema.columns
                WHERE table_schema=DATABASE() AND table_name='proveedor' AND (
                    (column_name='id' AND data_type='bigint' AND column_key='PRI' AND extra LIKE '%auto_increment%')
                    OR (column_name='nombre' AND column_type='varchar(120)' AND is_nullable='NO')
                    OR (column_name IN ('url_de_planilla','url_de_fotos') AND column_type='varchar(500)' AND is_nullable='YES')
                    OR (column_name='creado_en' AND column_type='datetime(6)' AND is_nullable='NO'))
                """, String.class)).containsExactlyInAnyOrder("id", "nombre", "url_de_planilla", "url_de_fotos", "creado_en");
        assertThat(sql.queryForObject("""
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema=DATABASE() AND table_name='articulo_de_proveedor'
                AND column_name='id' AND column_key='PRI' AND extra LIKE '%auto_increment%'
                """, Integer.class)).isOne();
        String alta = "INSERT INTO proveedor (nombre,creado_en) VALUES ('Segundo',NOW(6))";
        sql.update(alta);
        assertThatThrownBy(() -> sql.update(alta)).isInstanceOf(DataIntegrityViolationException.class);
        long segundo = sql.queryForObject("SELECT id FROM proveedor WHERE nombre='Segundo'", Long.class);
        String articulo = """
                INSERT INTO articulo_de_proveedor (proveedor_id,codigo,descripcion,precio_con_iva)
                VALUES (?,'ABC','Otro',100)
                """;
        String producto = "INSERT INTO product (category_id,name,price,code,proveedor_id) VALUES (1,'Otro',100,'ABC',?)";
        for (String insertar : java.util.List.of(articulo, producto)) {
            sql.update(insertar, segundo);
            assertThatThrownBy(() -> sql.update(insertar, segundo)).isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> sql.update(insertar, 99999)).isInstanceOf(DataIntegrityViolationException.class);
        }
        for (String tabla : java.util.List.of("product", "articulo_de_proveedor", "importacion_de_lista")) {
            assertThatThrownBy(() -> sql.update("UPDATE " + tabla + " SET proveedor_id=NULL"))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
    }
}
