package com.catalogo.api.service.foto.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.catalogo.api.domain.Category;
import com.catalogo.api.domain.Product;
import com.catalogo.api.domain.Proveedor;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.service.foto.SubidaACloudinaryService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.slf4j.LoggerFactory;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FotosDeProveedorServiceImplTest {

    private static final Proveedor PRINCIPAL = Proveedor.builder().id(1L)
            .urlDeFotos("https://efrenlopezonline.com.ar/Images/Productos/L/").build();
    private static final Category LIBRERIA = Category.builder().id(1L).name("Librería").displayOrder(0).active(true).build();

    @Mock
    private SubidaACloudinaryService subida;

    @Mock
    private ProductRepository productRepository;

    private final List<Product> productos = new ArrayList<>();
    private ListAppender<ILoggingEvent> registro;

    @BeforeEach
    void setUp() {
        when(subida.configurada()).thenReturn(true);
        when(subida.subirDesdeUrl(anyString(), anyString())).thenAnswer(invocation ->
                "https://res.cloudinary.com/romy/image/upload/romy/" + invocation.getArgument(1) + ".jpg");
        when(productRepository.findByProveedorIdAndCodeIgnoreCase(eq(1L), anyString())).thenAnswer(invocation -> {
            String codigo = invocation.getArgument(1);
            return productos.stream()
                    .filter(producto -> producto.getCode() != null && producto.getCode().equalsIgnoreCase(codigo.strip()))
                    .findFirst();
        });
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(productRepository.guardarImagenSiFalta(anyLong(), anyString())).thenAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            String url = invocation.getArgument(1);
            return productos.stream()
                    .filter(producto -> producto.getId().equals(id))
                    .filter(producto -> producto.getImageUrl() == null || producto.getImageUrl().isBlank())
                    .peek(producto -> producto.setImageUrl(url))
                    .mapToInt(producto -> 1)
                    .sum();
        });

        registro = new ListAppender<>();
        registro.start();
        ((Logger) LoggerFactory.getLogger(FotosDeProveedorServiceImpl.class)).addAppender(registro);
    }

    @AfterEach
    void tearDown() {
        ((Logger) LoggerFactory.getLogger(FotosDeProveedorServiceImpl.class)).detachAppender(registro);
    }

    private FotosDeProveedorServiceImpl servicio() {
        return new FotosDeProveedorServiceImpl(subida, productRepository, Runnable::run);
    }

    private Product producto(String codigo, String imagen) {
        Product producto = Product.builder()
                .id((long) productos.size() + 1)
                .proveedor(PRINCIPAL)
                .code(codigo)
                .category(LIBRERIA)
                .name("Producto " + codigo)
                .imageUrl(imagen)
                .price(new BigDecimal("1000.00"))
                .active(true)
                .displayOrder(0)
                .build();
        productos.add(producto);
        return producto;
    }

    @Test
    void subeLaFotoDelProveedorConUnIdentificadorDelProductoQueNoLlevaElCodigo() {
        Product boligrafo = producto("33754", null);

        servicio().encolar(PRINCIPAL, List.of("33754"));

        verify(subida).subirDesdeUrl(
                "https://efrenlopezonline.com.ar/Images/Productos/L/33754.jpg", "producto-" + boligrafo.getId());
    }

    @Test
    void elIdentificadorPublicoDeLaFotoNuncaContieneElCodigoDelProveedor() {
        producto("33754", null);
        ArgumentCaptor<String> identificador = ArgumentCaptor.forClass(String.class);

        servicio().encolar(PRINCIPAL, List.of("33754"));

        verify(subida).subirDesdeUrl(anyString(), identificador.capture());
        assertThat(identificador.getValue()).doesNotContain("33754").doesNotContain("proveedor");
    }

    @Test
    void conLaSubidaBienGuardaSoloLaUrlDeLaImagenDelProductoSinFoto() {
        Product boligrafo = producto("33754", null);
        String url = "https://res.cloudinary.com/romy/image/upload/romy/producto-" + boligrafo.getId() + ".jpg";

        servicio().encolar(PRINCIPAL, List.of("33754"));

        verify(productRepository).guardarImagenSiFalta(boligrafo.getId(), url);
        assertThat(boligrafo.getImageUrl()).isEqualTo(url);
    }

    @Test
    void laFotoNuncaSeGuardaReescribiendoElProductoEntero() {
        producto("33754", null);

        servicio().encolar(PRINCIPAL, List.of("33754"));

        verify(productRepository, never()).save(any());
        verify(productRepository, never()).saveAndFlush(any());
        verify(productRepository, never()).saveAll(any());
    }

    @Test
    void nuncaPisaUnaFotoQueElProductoYaTiene() {
        Product boligrafo = producto("33754", "https://res.cloudinary.com/romy/image/upload/a-mano.jpg");

        servicio().encolar(PRINCIPAL, List.of("33754"));

        assertThat(boligrafo.getImageUrl()).isEqualTo("https://res.cloudinary.com/romy/image/upload/a-mano.jpg");
        verify(productRepository, never()).save(any());
    }

    @Test
    void siElProductoRecibioUnaFotoMientrasSeSubiaNoLaPisa() {
        Product boligrafo = producto("33754", null);
        when(subida.subirDesdeUrl(anyString(), anyString())).thenAnswer(invocation -> {
            boligrafo.setImageUrl("https://res.cloudinary.com/romy/image/upload/a-mano.jpg");
            return "https://res.cloudinary.com/romy/image/upload/romy/producto-1.jpg";
        });

        servicio().encolar(PRINCIPAL, List.of("33754"));

        assertThat(boligrafo.getImageUrl()).isEqualTo("https://res.cloudinary.com/romy/image/upload/a-mano.jpg");
        verify(productRepository, never()).save(any());
    }

    @Test
    void devuelveCuantosCodigosEncolo() {
        producto("33754", null);
        producto("33755", null);
        producto("33756", null);

        int encolados = servicio().encolar(PRINCIPAL, List.of("33754", "33755", "33756"));

        assertThat(encolados).isEqualTo(3);
    }

    @Test
    void procesaTodosLosCodigosEncolados() {
        Product uno = producto("33754", null);
        Product otro = producto("33755", null);

        servicio().encolar(PRINCIPAL, List.of("33754", "33755"));

        assertThat(uno.getImageUrl()).endsWith("producto-" + uno.getId() + ".jpg");
        assertThat(otro.getImageUrl()).endsWith("producto-" + otro.getId() + ".jpg");
    }

    @Test
    void unaFallaDeLaSubidaNoCortaElRestoDeLaCola() {
        Product falla = producto("33754", null);
        Product sigue = producto("33755", null);
        when(subida.subirDesdeUrl(eq("https://efrenlopezonline.com.ar/Images/Productos/L/33754.jpg"), anyString()))
                .thenThrow(new IllegalStateException("Cloudinary no pudo traer la imagen"));

        assertThatCode(() -> servicio().encolar(PRINCIPAL, List.of("33754", "33755"))).doesNotThrowAnyException();

        assertThat(falla.getImageUrl()).isNull();
        assertThat(sigue.getImageUrl()).endsWith("producto-" + sigue.getId() + ".jpg");
    }

    @Test
    void registraEnElLogElCodigoCuyaFotoNoSePudoSubir() {
        producto("33754", null);
        when(subida.subirDesdeUrl(anyString(), anyString()))
                .thenThrow(new IllegalStateException("Cloudinary no pudo traer la imagen"));

        servicio().encolar(PRINCIPAL, List.of("33754"));

        assertThat(registro.list).extracting(ILoggingEvent::getFormattedMessage)
                .anySatisfy(mensaje -> assertThat(mensaje).contains("33754"));
    }

    @Test
    void siElProductoYaNoExisteNoGuardaNadaNiFalla() {
        assertThatCode(() -> servicio().encolar(PRINCIPAL, List.of("33754"))).doesNotThrowAnyException();

        verify(productRepository, never()).guardarImagenSiFalta(anyLong(), anyString());
    }

    @Test
    void sinCloudinaryConfiguradoNoEncolaNiSubeNada() {
        producto("33754", null);
        when(subida.configurada()).thenReturn(false);

        int encolados = servicio().encolar(PRINCIPAL, List.of("33754"));

        assertThat(encolados).isZero();
        verify(subida, never()).subirDesdeUrl(anyString(), anyString());
        verify(productRepository, never()).guardarImagenSiFalta(anyLong(), anyString());
    }

    @Test
    void unCodigoQueYaEstaEnLaColaNoSeEncolaDosVeces() {
        producto("33754", null);
        List<Runnable> pendientes = new ArrayList<>();
        Executor diferido = pendientes::add;
        FotosDeProveedorServiceImpl servicio = new FotosDeProveedorServiceImpl(subida, productRepository, diferido);

        servicio.encolar(PRINCIPAL, List.of("33754"));
        servicio.encolar(PRINCIPAL, List.of("33754"));
        while (!pendientes.isEmpty()) {
            pendientes.removeFirst().run();
        }

        verify(subida, times(1)).subirDesdeUrl(anyString(), eq("producto-1"));
    }

    @Test
    void unCodigoRepetidoEnElMismoPedidoSeSubeUnaSolaVez() {
        producto("33754", null);

        servicio().encolar(PRINCIPAL, List.of("33754", "33754"));

        verify(subida, times(1)).subirDesdeUrl(anyString(), eq("producto-1"));
    }

    @Test
    void unCodigoYaProcesadoSePuedeVolverAEncolar() {
        producto("33754", null);
        FotosDeProveedorServiceImpl servicio = servicio();
        when(subida.subirDesdeUrl(anyString(), anyString()))
                .thenThrow(new IllegalStateException("sin foto"))
                .thenReturn("https://res.cloudinary.com/romy/image/upload/romy/producto-1.jpg");

        servicio.encolar(PRINCIPAL, List.of("33754"));
        servicio.encolar(PRINCIPAL, List.of("33754"));

        verify(subida, times(2)).subirDesdeUrl(anyString(), eq("producto-1"));
    }

    @Test
    void dosProveedoresConElMismoCodigoEncolanFotosIndependientes() {
        var norte = Proveedor.builder().id(2L).urlDeFotos("https://norte.test/").build();
        var sur = Proveedor.builder().id(3L).urlDeFotos("https://sur.test/").build();
        var primero = producto("ABC", null);
        primero.setProveedor(norte);
        var segundo = producto("ABC", null);
        segundo.setProveedor(sur);
        when(productRepository.findByProveedorIdAndCodeIgnoreCase(2L, "ABC"))
                .thenReturn(java.util.Optional.of(primero));
        when(productRepository.findByProveedorIdAndCodeIgnoreCase(3L, "ABC"))
                .thenReturn(java.util.Optional.of(segundo));
        List<Runnable> pendientes = new ArrayList<>();
        var fotos = new FotosDeProveedorServiceImpl(subida, productRepository, pendientes::add);

        assertThat(fotos.encolar(norte, List.of("ABC"))).isOne();
        assertThat(fotos.encolar(sur, List.of("ABC"))).isOne();
        pendientes.forEach(Runnable::run);

        verify(subida).subirDesdeUrl("https://norte.test/ABC.jpg", "producto-" + primero.getId());
        verify(subida).subirDesdeUrl("https://sur.test/ABC.jpg", "producto-" + segundo.getId());
    }

    @Test
    void sinUrlDelProveedorNoProgramaNingunaDescarga() {
        List<Runnable> pendientes = new ArrayList<>();
        var fotos = new FotosDeProveedorServiceImpl(subida, productRepository, pendientes::add);
        var proveedor = Proveedor.builder().id(2L).build();

        assertThat(fotos.encolar(proveedor, List.of("ABC"))).isZero();
        assertThat(pendientes).isEmpty();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
    void descartaLaFotoSiDuranteLaDescargaCambioElProveedorOElCodigo(boolean cambiaProveedor) {
        var articulo = producto("33754", null);
        when(subida.subirDesdeUrl(anyString(), anyString())).thenAnswer(llamada -> {
            if (cambiaProveedor) {
                articulo.setProveedor(Proveedor.builder().id(2L).build());
            } else {
                articulo.setCode("33755");
            }
            return "https://foto.test/33754.jpg";
        });

        servicio().encolar(PRINCIPAL, List.of("33754"));

        verify(subida).subirDesdeUrl(anyString(), anyString());
        assertThat(articulo.getImageUrl()).isNull();
    }
}
