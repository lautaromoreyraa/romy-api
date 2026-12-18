package com.catalogo.api.service.listaDelProveedor.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.catalogo.api.domain.ArticuloDeProveedor;
import com.catalogo.api.domain.Category;
import com.catalogo.api.domain.Product;
import com.catalogo.api.dto.request.CargaDeArticulosRequest;
import com.catalogo.api.fixture.RelojDePrueba;
import com.catalogo.api.repository.ArticuloDeProveedorRepository;
import com.catalogo.api.repository.BusinessConfigRepository;
import com.catalogo.api.repository.CategoryRepository;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.service.foto.FotosDeProveedorService;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

class ListaDelProveedorServiceImplTest {

    private static Transactional transaccionDe(Method metodo) {
        if (metodo.isAnnotationPresent(Transactional.class)) {
            return metodo.getAnnotation(Transactional.class);
        }
        return ListaDelProveedorServiceImpl.class.getAnnotation(Transactional.class);
    }

    @Test
    void subirLaListaEsUnaSolaTransaccionDeEscrituraParaQueSeaTodoONada() throws NoSuchMethodException {
        Transactional transaccion = transaccionDe(ListaDelProveedorServiceImpl.class.getMethod("subir", InputStream.class));

        assertThat(transaccion).isNotNull();
        assertThat(transaccion.readOnly()).isFalse();
    }

    @Test
    void cargarLosElegidosEsUnaSolaTransaccionDeEscrituraParaQueSeaTodoONada() throws NoSuchMethodException {
        Transactional transaccion = transaccionDe(
                ListaDelProveedorServiceImpl.class.getMethod("cargar", CargaDeArticulosRequest.class));

        assertThat(transaccion).isNotNull();
        assertThat(transaccion.readOnly()).isFalse();
    }

    @Test
    void recalcularLosPreciosEsUnaTransaccionDeEscritura() throws NoSuchMethodException {
        Transactional transaccion = transaccionDe(ListaDelProveedorServiceImpl.class.getMethod("recalcularPrecios"));

        assertThat(transaccion).isNotNull();
        assertThat(transaccion.readOnly()).isFalse();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    @SuppressWarnings("unchecked")
    void unArticuloSinDescripcionSeCargaComoArticuloSinNombreSinMostrarElCodigo(String descripcion) {
        ArticuloDeProveedorRepository articulos = mock(ArticuloDeProveedorRepository.class);
        ProductRepository productos = mock(ProductRepository.class);
        CategoryRepository categorias = mock(CategoryRepository.class);
        BusinessConfigRepository configuracion = mock(BusinessConfigRepository.class);
        Category libreria = Category.builder().id(1L).name("Librería").displayOrder(0).active(true).build();
        when(categorias.findById(1L)).thenReturn(Optional.of(libreria));
        when(articulos.findAllById(any())).thenReturn(List.of(ArticuloDeProveedor.builder()
                .codigo("33754")
                .descripcion(descripcion)
                .precioConIva(new BigDecimal("1000.00"))
                .build()));
        when(productos.findByCodeIn(anyCollection())).thenReturn(List.of());
        when(productos.findMaxDisplayOrderByCategoryId(1L)).thenReturn(-1);
        when(configuracion.findFirstByOrderByIdAsc()).thenReturn(Optional.empty());
        ListaDelProveedorServiceImpl servicio = new ListaDelProveedorServiceImpl(articulos, productos, categorias,
                configuracion, mock(FotosDeProveedorService.class), mock(JdbcTemplate.class),
                new RelojDePrueba(Instant.parse("2026-12-18T12:00:00Z")));

        servicio.cargar(new CargaDeArticulosRequest(List.of("33754"), 1L));

        ArgumentCaptor<Iterable<Product>> guardados = ArgumentCaptor.forClass(Iterable.class);
        verify(productos).saveAll(guardados.capture());
        assertThat(guardados.getValue()).singleElement().satisfies(producto -> {
            assertThat(producto.getName()).isEqualTo("Artículo sin nombre");
            assertThat(producto.getName()).doesNotContain("33754");
        });
    }
}
