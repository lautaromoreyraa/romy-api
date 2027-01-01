package com.catalogo.api.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.catalogo.api.domain.Category;
import com.catalogo.api.domain.Product;
import com.catalogo.api.repository.ProveedorRepository;
import com.catalogo.api.fixture.FixtureDeMysql;
import com.catalogo.api.repository.CategoryRepository;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.service.foto.SubidaACloudinaryService;
import com.catalogo.api.service.foto.impl.FotosDeProveedorServiceImpl;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@Import(FixtureDeMysql.class)
@SpringBootTest(properties = {
        "app.jwt.secret=integration-test-secret-key-at-least-32-bytes-long",
        "app.jwt.expiration-hours=8",
        "app.admin.username=admin",
        "app.admin.password-hash=$2a$10$1lBUFJewmbH3jPlhO7yFEuCRUTSGxf26k7CByJ4HqBvVA2GVdb/xu"
})
class FotosDeProveedorIntegrationTest {

    @Autowired
    private ProveedorRepository proveedores;

    private static final String FOTO = "https://res.cloudinary.com/romy/image/upload/romy/producto-1.jpg";
    private static final String FOTO_A_MANO = "https://res.cloudinary.com/romy/image/upload/a-mano.jpg";

    @MockitoBean
    private SubidaACloudinaryService subida;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Category categoria;

    @BeforeEach
    void setUp() {
        categoria = categoryRepository.save(Category.builder()
                .name("Fotos " + System.nanoTime())
                .displayOrder(0)
                .active(true)
                .build());
    }

    private Product guardar(String codigo, String imagen) {
        return productRepository.save(Product.builder()
                .category(categoria)
                .proveedor(proveedores.findById(1L).orElseThrow())
                .code(codigo)
                .name("Bolígrafo")
                .imageUrl(imagen)
                .price(new BigDecimal("1000.00"))
                .active(true)
                .displayOrder(0)
                .build());
    }

    private Map<String, Object> fila(Product producto) {
        return jdbcTemplate.queryForMap(
                "SELECT image_url, price, active, sin_stock, name FROM product WHERE id = ?", producto.getId());
    }

    private static String codigoNuevo() {
        return "F" + System.nanoTime();
    }

    @Test
    void guardarLaImagenSiFaltaLaPoneEnUnProductoSinImagen() {
        Product producto = guardar(codigoNuevo(), null);

        int cambiados = productRepository.guardarImagenSiFalta(producto.getId(), FOTO);

        assertThat(cambiados).isEqualTo(1);
        assertThat(fila(producto).get("image_url")).isEqualTo(FOTO);
    }

    @Test
    void guardarLaImagenSiFaltaTambienCompletaUnaImagenVacia() {
        Product producto = guardar(codigoNuevo(), "");

        int cambiados = productRepository.guardarImagenSiFalta(producto.getId(), FOTO);

        assertThat(cambiados).isEqualTo(1);
        assertThat(fila(producto).get("image_url")).isEqualTo(FOTO);
    }

    @Test
    void guardarLaImagenSiFaltaNoPisaUnaImagenQueElProductoYaTiene() {
        Product producto = guardar(codigoNuevo(), FOTO_A_MANO);

        int cambiados = productRepository.guardarImagenSiFalta(producto.getId(), FOTO);

        assertThat(cambiados).isZero();
        assertThat(fila(producto).get("image_url")).isEqualTo(FOTO_A_MANO);
    }

    @Test
    void guardarLaImagenSiFaltaSoloTocaLaImagenYConservaLoQueRomyCambioEnElPanel() {
        Product producto = guardar(codigoNuevo(), null);
        jdbcTemplate.update("UPDATE product SET price = 2500.00, sin_stock = TRUE, name = 'Bolígrafo azul' WHERE id = ?",
                producto.getId());

        productRepository.guardarImagenSiFalta(producto.getId(), FOTO);

        Map<String, Object> fila = fila(producto);
        assertThat(fila.get("image_url")).isEqualTo(FOTO);
        assertThat((BigDecimal) fila.get("price")).isEqualByComparingTo("2500.00");
        assertThat(fila.get("sin_stock")).isEqualTo(true);
        assertThat(fila.get("name")).isEqualTo("Bolígrafo azul");
    }

    @Test
    void unCambioDePrecioHechoMientrasSeSubiaLaFotoSeConserva() {
        String codigo = codigoNuevo();
        Product producto = guardar(codigo, null);
        when(subida.configurada()).thenReturn(true);
        when(subida.subirDesdeUrl(anyString(), anyString())).thenAnswer(invocacion -> {
            jdbcTemplate.update("UPDATE product SET price = 2500.00 WHERE id = ?", producto.getId());
            return FOTO;
        });
        FotosDeProveedorServiceImpl fotos = new FotosDeProveedorServiceImpl(subida, productRepository, Runnable::run);

        fotos.encolar(proveedores.findById(1L).orElseThrow(), List.of(codigo));

        Map<String, Object> fila = fila(producto);
        assertThat(fila.get("image_url")).isEqualTo(FOTO);
        assertThat((BigDecimal) fila.get("price")).isEqualByComparingTo("2500.00");
    }
}
