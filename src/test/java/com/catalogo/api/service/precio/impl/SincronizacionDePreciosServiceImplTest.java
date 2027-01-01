package com.catalogo.api.service.precio.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.catalogo.api.config.PropiedadesDePlanillaDePrecios;
import com.catalogo.api.domain.Category;
import com.catalogo.api.domain.Product;
import com.catalogo.api.domain.Proveedor;
import com.catalogo.api.domain.ProductVariant;
import com.catalogo.api.dto.response.SincronizacionDePreciosResponse;
import com.catalogo.api.exception.PlanillaDePreciosException;
import com.catalogo.api.exception.PlanillaNoConfiguradaException;
import com.catalogo.api.fixture.RelojDePrueba;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.repository.ProveedorRepository;
import com.catalogo.api.service.precio.DescargaDePlanillaService;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SincronizacionDePreciosServiceImplTest {

    private static final Proveedor PRINCIPAL = Proveedor.builder().id(1L).nombre("Principal").build();
    private static final String URL = "https://docs.google.com/spreadsheets/d/e/planilla/pub?output=csv";
    private static final Duration VIGENCIA = Duration.ofMinutes(5);
    private static final Category PIZZAS = Category.builder().id(1L).name("Pizzas").displayOrder(0).active(true).build();

    @Mock
    private ProveedorRepository proveedores;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private DescargaDePlanillaService descarga;

    private final List<Product> productos = new ArrayList<>();
    private final RelojDePrueba reloj = new RelojDePrueba(Instant.parse("2026-12-01T12:00:00Z"));
    private ListAppender<ILoggingEvent> registro;

    @BeforeEach
    void setUp() {
        when(proveedores.findAllByOrderByNombreAsc()).thenReturn(List.of(PRINCIPAL));
        when(proveedores.findById(1L)).thenReturn(java.util.Optional.of(PRINCIPAL));
        when(productRepository.findByProveedorIdAndCodeIsNotNull(1L)).thenAnswer(invocation ->
                productos.stream().filter(producto -> producto.getCode() != null).toList());
        when(productRepository.findAll()).thenAnswer(invocation -> List.copyOf(productos));
        org.mockito.Mockito.lenient().when(productRepository.findByProveedorIdAndCodeIgnoreCase(any(), anyString())).thenAnswer(invocation -> {
            String codigo = invocation.getArgument(1);
            return productos.stream()
                    .filter(producto -> producto.getCode() != null && producto.getCode().equalsIgnoreCase(codigo.trim()))
                    .findFirst();
        });

        registro = new ListAppender<>();
        registro.start();
        ((Logger) LoggerFactory.getLogger(SincronizacionDePreciosServiceImpl.class)).addAppender(registro);
    }

    @AfterEach
    void tearDown() {
        ((Logger) LoggerFactory.getLogger(SincronizacionDePreciosServiceImpl.class)).detachAppender(registro);
    }

    private SincronizacionDePreciosServiceImpl servicio() {
        var principal = Proveedor.builder().id(1L).nombre("Principal").urlDePlanilla(URL).build();
        when(proveedores.findAllByOrderByNombreAsc()).thenReturn(List.of(principal));
        when(proveedores.findById(1L)).thenReturn(java.util.Optional.of(principal));
        return servicioConUrl(URL);
    }

    private SincronizacionDePreciosServiceImpl servicioConUrl(String url) {
        return new SincronizacionDePreciosServiceImpl(
                productRepository, descarga, new PropiedadesDePlanillaDePrecios(url, VIGENCIA), reloj, proveedores,
                org.springframework.transaction.support.TransactionOperations.withoutTransaction());
    }

    private Product producto(long id, String codigo, String precio) {
        Product producto = Product.builder()
                .id(id)
                .proveedor(PRINCIPAL)
                .code(codigo)
                .category(PIZZAS)
                .name("Producto " + id)
                .price(new BigDecimal(precio))
                .active(true)
                .displayOrder(0)
                .build();
        producto.setVariants(new ArrayList<>(List.of(ProductVariant.builder()
                .id(id * 100)
                .product(producto)
                .name("Extra queso")
                .price(new BigDecimal("800.00"))
                .active(true)
                .build())));
        productos.add(producto);
        return producto;
    }

    private void planilla(String csv) {
        when(descarga.descargar(URL)).thenReturn(csv);
    }

    @Test
    void actualizaElPrecioDelProductoCuyoCodigoEstaEnLaPlanilla() {
        Product muzza = producto(1, "PIZ-01", "8000.00");
        planilla("codigo,precio\nPIZ-01,\"$ 8.500,00\"\n");

        SincronizacionDePreciosResponse respuesta = servicio().sincronizar(1L).getFirst();

        assertThat(muzza.getPrice()).isEqualByComparingTo("8500.00");
        assertThat(respuesta.actualizados()).isEqualTo(1);
        assertThat(respuesta.sinCambios()).isZero();
    }

    @Test
    void elCodigoDeLaPlanillaSeComparaSinDistinguirMayusculasYSinEspaciosAlrededor() {
        Product muzza = producto(1, "PIZ-01", "8000.00");
        planilla("codigo,precio\n  piz-01  ,9000\n");

        SincronizacionDePreciosResponse respuesta = servicio().sincronizar(1L).getFirst();

        assertThat(muzza.getPrice()).isEqualByComparingTo("9000.00");
        assertThat(respuesta.actualizados()).isEqualTo(1);
        assertThat(respuesta.codigosSinProducto()).isEmpty();
    }

    @Test
    void cuentaComoSinCambiosAlProductoQueYaTieneElPrecioDeLaPlanilla() {
        Product muzza = producto(1, "PIZ-01", "8000.00");
        planilla("codigo,precio\nPIZ-01,8.000\n");

        SincronizacionDePreciosResponse respuesta = servicio().sincronizar(1L).getFirst();

        assertThat(muzza.getPrice()).isEqualByComparingTo("8000.00");
        assertThat(respuesta.actualizados()).isZero();
        assertThat(respuesta.sinCambios()).isEqualTo(1);
    }

    @Test
    void listaLosCodigosQueNoTieneNingunProductoEnElOrdenDeLaPlanilla() {
        producto(1, "PIZ-01", "8000.00");
        planilla("codigo,precio\nZZZ-9,100\nPIZ-01,8000\nAAA-1,200\nMMM-5,300\n");

        SincronizacionDePreciosResponse respuesta = servicio().sincronizar(1L).getFirst();

        assertThat(respuesta.codigosSinProducto()).containsExactly("ZZZ-9", "AAA-1", "MMM-5");
    }

    @Test
    void reportaComoInvalidaLaFilaConCodigoVacioContandoElEncabezadoComoFilaUno() {
        producto(1, "PIZ-01", "8000.00");
        planilla("codigo,precio\nPIZ-01,8000\n,9000\n   ,9500\n");

        SincronizacionDePreciosResponse respuesta = servicio().sincronizar(1L).getFirst();

        assertThat(respuesta.filasInvalidas()).containsExactly(3, 4);
    }

    @Test
    void reportaComoInvalidaLaFilaConUnPrecioQueNoSeInterpretaYNoTocaElProducto() {
        Product muzza = producto(1, "PIZ-01", "8000.00");
        planilla("codigo,precio\nPIZ-01,consultar\n");

        SincronizacionDePreciosResponse respuesta = servicio().sincronizar(1L).getFirst();

        assertThat(muzza.getPrice()).isEqualByComparingTo("8000.00");
        assertThat(respuesta.filasInvalidas()).containsExactly(2);
        assertThat(respuesta.actualizados()).isZero();
        assertThat(respuesta.sinCambios()).isZero();
    }

    @Test
    void reportaComoInvalidaLaFilaConPrecioVacioONegativo() {
        Product muzza = producto(1, "PIZ-01", "8000.00");
        Product fugazza = producto(2, "PIZ-02", "8500.00");
        planilla("codigo,precio\nPIZ-01,\nPIZ-02,-100\n");

        SincronizacionDePreciosResponse respuesta = servicio().sincronizar(1L).getFirst();

        assertThat(muzza.getPrice()).isEqualByComparingTo("8000.00");
        assertThat(fugazza.getPrice()).isEqualByComparingTo("8500.00");
        assertThat(respuesta.filasInvalidas()).containsExactly(2, 3);
    }

    @Test
    void conUnCodigoRepetidoValeLaPrimeraAparicionYLasSiguientesSonInvalidas() {
        Product muzza = producto(1, "PIZ-01", "8000.00");
        planilla("codigo,precio\nPIZ-01,9000\npiz-01,9999\nPIZ-01 ,1\n");

        SincronizacionDePreciosResponse respuesta = servicio().sincronizar(1L).getFirst();

        assertThat(muzza.getPrice()).isEqualByComparingTo("9000.00");
        assertThat(respuesta.actualizados()).isEqualTo(1);
        assertThat(respuesta.filasInvalidas()).containsExactly(3, 4);
    }

    @Test
    void noTocaLosProductosSinCodigoNiLosQueNoEstanEnLaPlanilla() {
        Product sinCodigo = producto(1, null, "1000.00");
        Product otro = producto(2, "OTRO-1", "2000.00");
        Product muzza = producto(3, "PIZ-01", "8000.00");
        planilla("codigo,precio\nPIZ-01,9000\n");

        SincronizacionDePreciosResponse respuesta = servicio().sincronizar(1L).getFirst();

        assertThat(sinCodigo.getPrice()).isEqualByComparingTo("1000.00");
        assertThat(otro.getPrice()).isEqualByComparingTo("2000.00");
        assertThat(muzza.getPrice()).isEqualByComparingTo("9000.00");
        assertThat(respuesta.actualizados()).isEqualTo(1);
        assertThat(respuesta.sinCambios()).isZero();
    }

    @Test
    void nuncaTocaElPrecioDeLasVariantes() {
        Product muzza = producto(1, "PIZ-01", "8000.00");
        planilla("codigo,precio\nPIZ-01,9000\n");

        servicio().sincronizar(1L);

        assertThat(muzza.getVariants()).hasSize(1);
        assertThat(muzza.getVariants().get(0).getPrice()).isEqualByComparingTo("800.00");
        assertThat(muzza.getVariants().get(0).getName()).isEqualTo("Extra queso");
    }

    @Test
    void devuelveElResumenCompletoDeLaSincronizacion() {
        producto(1, "PIZ-01", "8000.00");
        producto(2, "PIZ-02", "8500.00");
        Product especial = producto(3, "ESP-01", "7000.00");
        producto(4, null, "100.00");
        planilla("""
                Producto,Código,Precio
                Muzzarella,PIZ-01,"$ 8.800,00"
                Fugazza,PIZ-02,"$ 8.500,00"
                Calzone,CAL-01,"$ 9.000,00"
                Napolitana,,"$ 9.100,00"
                Muzzarella otra vez,PIZ-01,"$ 1,00"
                Especial,ESP-01,a confirmar
                """);

        SincronizacionDePreciosResponse respuesta = servicio().sincronizar(1L).getFirst();

        assertThat(respuesta).isEqualTo(new SincronizacionDePreciosResponse(1L, "Principal",
                1, 1, List.of("CAL-01"), List.of(5, 6, 7)));
        assertThat(especial.getPrice()).isEqualByComparingTo("7000.00");
    }

    @Test
    void leeLosPreciosEntreComillasConComasYProductosConSaltosDeLinea() {
        Product muzza = producto(1, "PIZ-01", "8000.00");
        planilla("Producto,codigo,precio\r\n\"Muzzarella\r\ngrande, con aceitunas\",PIZ-01,\"1.234,50\"\r\n");

        servicio().sincronizar(1L);

        assertThat(muzza.getPrice()).isEqualByComparingTo("1235.00");
    }

    @Test
    void encuentraLasColumnasSinDistinguirMayusculasTildesNiEspaciosAlrededor() {
        Product muzza = producto(1, "PIZ-01", "8000.00");
        planilla("  CÓDIGO , PRECIO \nPIZ-01,9000\n");

        servicio().sincronizar(1L);

        assertThat(muzza.getPrice()).isEqualByComparingTo("9000.00");
    }

    @Test
    void encuentraLasColumnasEnCualquierOrdenEIgnoraLasDemas() {
        Product muzza = producto(1, "PIZ-01", "8000.00");
        planilla("Precio,Producto,Notas,Código,Stock\n9000,Muzzarella,la de siempre,PIZ-01,10\n");

        SincronizacionDePreciosResponse respuesta = servicio().sincronizar(1L).getFirst();

        assertThat(muzza.getPrice()).isEqualByComparingTo("9000.00");
        assertThat(respuesta.filasInvalidas()).isEmpty();
    }

    @Test
    void conSoloElEncabezadoNoActualizaNada() {
        Product muzza = producto(1, "PIZ-01", "8000.00");
        planilla("codigo,precio\n");

        SincronizacionDePreciosResponse respuesta = servicio().sincronizar(1L).getFirst();

        assertThat(muzza.getPrice()).isEqualByComparingTo("8000.00");
        assertThat(respuesta).isEqualTo(new SincronizacionDePreciosResponse(1L, "Principal", 0, 0, List.of(), List.of()));
    }

    @Test
    void fallaSiLaPlanillaNoTieneLaColumnaPrecioYNoCambiaNingunPrecio() {
        Product muzza = producto(1, "PIZ-01", "8000.00");
        planilla("codigo,importe\nPIZ-01,9000\n");

        assertThatThrownBy(() -> servicio().sincronizar(1L)).isInstanceOf(PlanillaDePreciosException.class);
        assertThat(muzza.getPrice()).isEqualByComparingTo("8000.00");
    }

    @Test
    void fallaSiLaPlanillaNoTieneLaColumnaCodigoYNoCambiaNingunPrecio() {
        Product muzza = producto(1, "PIZ-01", "8000.00");
        planilla("producto,precio\nPIZ-01,9000\n");

        assertThatThrownBy(() -> servicio().sincronizar(1L)).isInstanceOf(PlanillaDePreciosException.class);
        assertThat(muzza.getPrice()).isEqualByComparingTo("8000.00");
    }

    @Test
    void fallaSiLaPlanillaEstaVacia() {
        planilla("");

        assertThatThrownBy(() -> servicio().sincronizar(1L)).isInstanceOf(PlanillaDePreciosException.class);
    }

    @Test
    void siLaDescargaFallaPropagaElErrorYNoCambiaNingunPrecio() {
        Product muzza = producto(1, "PIZ-01", "8000.00");
        when(descarga.descargar(URL)).thenThrow(PlanillaDePreciosException.class);

        assertThatThrownBy(() -> servicio().sincronizar(1L)).isInstanceOf(PlanillaDePreciosException.class);
        assertThat(muzza.getPrice()).isEqualByComparingTo("8000.00");
    }

    @Test
    void laDescargaCorreFueraDeLaTransaccionYLaEscrituraSeEjecutaEnTransaccion() throws NoSuchMethodException {
        Method sincronizar = SincronizacionDePreciosServiceImpl.class.getMethod("sincronizar", Long.class);
        if (sincronizar.isAnnotationPresent(Transactional.class)) {
            assertThat(sincronizar.getAnnotation(Transactional.class).propagation())
                    .isEqualTo(org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED);
        }
        if (SincronizacionDePreciosServiceImpl.class.isAnnotationPresent(Transactional.class)) {
            assertThat(SincronizacionDePreciosServiceImpl.class.getAnnotation(Transactional.class).propagation())
                    .isEqualTo(org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED);
        }
        var tx = org.mockito.Mockito.mock(org.springframework.transaction.support.TransactionOperations.class);
        when(tx.execute(any())).thenAnswer(llamada -> {
            org.springframework.transaction.support.TransactionCallback<?> accion = llamada.getArgument(0);
            return accion.doInTransaction(new org.springframework.transaction.support.SimpleTransactionStatus());
        });
        var principal = Proveedor.builder().id(1L).nombre("Principal").urlDePlanilla(URL).build();
        when(proveedores.findById(1L)).thenReturn(java.util.Optional.of(principal));
        producto(1, "PIZ-01", "8000.00");
        planilla("codigo,precio\nPIZ-01,9000\n");
        var servicio = new SincronizacionDePreciosServiceImpl(
                productRepository, descarga, new PropiedadesDePlanillaDePrecios(URL, VIGENCIA), reloj, proveedores, tx);

        servicio.sincronizar(1L);

        org.mockito.InOrder orden = org.mockito.Mockito.inOrder(descarga, tx);
        orden.verify(descarga).descargar(URL);
        orden.verify(tx).execute(any());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void sinUrlConfiguradaSincronizarFallaConPlanillaNoConfiguradaYNoDescargaNada(String url) {
        Product muzza = producto(1, "PIZ-01", "8000.00");

        assertThatThrownBy(() -> servicioConUrl(url).sincronizar(1L))
                .isInstanceOf(PlanillaNoConfiguradaException.class);
        verify(descarga, never()).descargar(any());
        assertThat(muzza.getPrice()).isEqualByComparingTo("8000.00");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void sinUrlConfiguradaSincronizarSiVencioNoHaceNadaNiLanza(String url) {
        SincronizacionDePreciosServiceImpl servicio = servicioConUrl(url);

        assertThatCode(servicio::sincronizarSiVencio).doesNotThrowAnyException();
        reloj.avanzar(VIGENCIA.multipliedBy(10));
        assertThatCode(servicio::sincronizarSiVencio).doesNotThrowAnyException();

        verify(descarga, never()).descargar(any());
    }

    @Test
    void sincronizarSiVencioSincronizaLaPrimeraVezQueSeLlama() {
        Product muzza = producto(1, "PIZ-01", "8000.00");
        planilla("codigo,precio\nPIZ-01,9000\n");

        servicio().sincronizarSiVencio();

        assertThat(muzza.getPrice()).isEqualByComparingTo("9000.00");
        verify(descarga, times(1)).descargar(URL);
    }

    @Test
    void sincronizarSiVencioNoVuelveADescargarAntesDeQuePaseLaVigencia() {
        producto(1, "PIZ-01", "8000.00");
        planilla("codigo,precio\nPIZ-01,9000\n");
        SincronizacionDePreciosServiceImpl servicio = servicio();

        servicio.sincronizarSiVencio();
        reloj.avanzar(VIGENCIA.minusSeconds(1));
        servicio.sincronizarSiVencio();

        verify(descarga, times(1)).descargar(URL);
    }

    @Test
    void sincronizarSiVencioNoVuelveADescargarSiPasoExactamenteLaVigencia() {
        producto(1, "PIZ-01", "8000.00");
        planilla("codigo,precio\nPIZ-01,9000\n");
        SincronizacionDePreciosServiceImpl servicio = servicio();

        servicio.sincronizarSiVencio();
        reloj.avanzar(VIGENCIA);
        servicio.sincronizarSiVencio();

        verify(descarga, times(1)).descargar(URL);
    }

    @Test
    void sincronizarSiVencioVuelveADescargarCuandoPasoMasQueLaVigencia() {
        Product muzza = producto(1, "PIZ-01", "8000.00");
        when(descarga.descargar(URL))
                .thenReturn("codigo,precio\nPIZ-01,9000\n")
                .thenReturn("codigo,precio\nPIZ-01,9500\n");
        SincronizacionDePreciosServiceImpl servicio = servicio();

        servicio.sincronizarSiVencio();
        reloj.avanzar(VIGENCIA.plusSeconds(1));
        servicio.sincronizarSiVencio();

        verify(descarga, times(2)).descargar(URL);
        assertThat(muzza.getPrice()).isEqualByComparingTo("9500.00");
    }

    @Test
    void sincronizarSiVencioNoLanzaSiLaDescargaFallaYDejaLosPreciosDeLaBase() {
        Product muzza = producto(1, "PIZ-01", "8000.00");
        when(descarga.descargar(URL)).thenThrow(PlanillaDePreciosException.class);

        assertThatCode(() -> servicio().sincronizarSiVencio()).doesNotThrowAnyException();
        assertThat(muzza.getPrice()).isEqualByComparingTo("8000.00");
    }

    @Test
    void sincronizarSiVencioNoLanzaNiAnteUnErrorInesperado() {
        producto(1, "PIZ-01", "8000.00");
        when(descarga.descargar(URL)).thenThrow(new IllegalStateException("algo inesperado"));

        assertThatCode(() -> servicio().sincronizarSiVencio()).doesNotThrowAnyException();
    }

    @Test
    void sincronizarSiVencioNoLanzaSiLaPlanillaNoTieneLasColumnas() {
        producto(1, "PIZ-01", "8000.00");
        planilla("nombre,importe\nPIZ-01,9000\n");

        assertThatCode(() -> servicio().sincronizarSiVencio()).doesNotThrowAnyException();
    }

    @Test
    void sincronizarSiVencioRegistraElFalloConNivelWarn() {
        producto(1, "PIZ-01", "8000.00");
        when(descarga.descargar(URL)).thenThrow(PlanillaDePreciosException.class);

        servicio().sincronizarSiVencio();

        assertThat(registro.list).extracting(ILoggingEvent::getLevel).contains(Level.WARN);
    }

    @Test
    void unIntentoFallidoTambienCuentaYNoSeReintentaAntesDeLaVigencia() {
        producto(1, "PIZ-01", "8000.00");
        when(descarga.descargar(URL)).thenThrow(PlanillaDePreciosException.class);
        SincronizacionDePreciosServiceImpl servicio = servicio();

        servicio.sincronizarSiVencio();
        reloj.avanzar(VIGENCIA.minusSeconds(1));
        servicio.sincronizarSiVencio();

        verify(descarga, times(1)).descargar(URL);
    }

    @Test
    void despuesDeUnIntentoFallidoSeReintentaCuandoPasaLaVigencia() {
        Product muzza = producto(1, "PIZ-01", "8000.00");
        when(descarga.descargar(URL))
                .thenThrow(PlanillaDePreciosException.class)
                .thenReturn("codigo,precio\nPIZ-01,9000\n");
        SincronizacionDePreciosServiceImpl servicio = servicio();

        servicio.sincronizarSiVencio();
        reloj.avanzar(VIGENCIA.plusSeconds(1));
        servicio.sincronizarSiVencio();

        verify(descarga, times(2)).descargar(URL);
        assertThat(muzza.getPrice()).isEqualByComparingTo("9000.00");
    }

    @Test
    void dosPedidosALaVezConLaVigenciaVencidaDescarganUnaSolaVez() throws Exception {
        producto(1, "PIZ-01", "8000.00");
        CountDownLatch entroALaDescarga = new CountDownLatch(1);
        CountDownLatch liberarDescarga = new CountDownLatch(1);
        when(descarga.descargar(URL)).thenAnswer(invocation -> {
            entroALaDescarga.countDown();
            liberarDescarga.await(5, TimeUnit.SECONDS);
            return "codigo,precio\nPIZ-01,9000\n";
        });
        SincronizacionDePreciosServiceImpl servicio = servicio();
        List<Throwable> errores = new CopyOnWriteArrayList<>();

        Thread primero = new Thread(() -> ejecutar(servicio, errores));
        primero.start();
        assertThat(entroALaDescarga.await(5, TimeUnit.SECONDS)).isTrue();

        Thread segundo = new Thread(() -> ejecutar(servicio, errores));
        segundo.start();
        segundo.join(500);

        liberarDescarga.countDown();
        primero.join(5000);
        segundo.join(5000);

        assertThat(primero.isAlive()).isFalse();
        assertThat(segundo.isAlive()).isFalse();
        assertThat(errores).isEmpty();
        verify(descarga, times(1)).descargar(URL);
    }

    private static void ejecutar(SincronizacionDePreciosServiceImpl servicio, List<Throwable> errores) {
        try {
            servicio.sincronizarSiVencio();
        } catch (Throwable error) {
            errores.add(error);
        }
    }

    @Test
    void elProductoConCodigoQueNoApareceEnLaPlanillaNoSeCuentaEnElResumen() {
        producto(1, "PIZ-01", "8000.00");
        producto(2, "PIZ-02", "8500.00");
        planilla("codigo,precio\nPIZ-01,9000\n");

        SincronizacionDePreciosResponse respuesta = servicio().sincronizar(1L).getFirst();

        assertThat(respuesta.actualizados()).isEqualTo(1);
        assertThat(respuesta.sinCambios()).isZero();
        assertThat(respuesta.codigosSinProducto()).isEmpty();
        assertThat(respuesta.filasInvalidas()).isEmpty();
    }

    @Test
    void saltaSinInformarLasFilasEnBlancoYNumeraLasDemasPorSuPosicionEnLaPlanilla() {
        producto(1, "PIZ-01", "8000.00");
        planilla("codigo,precio\nPIZ-01,9000\n,\n  ,  \nZZZ-1,consultar\n");

        SincronizacionDePreciosResponse respuesta = servicio().sincronizar(1L).getFirst();

        assertThat(respuesta.filasInvalidas()).containsExactly(5);
        assertThat(respuesta.actualizados()).isEqualTo(1);
    }

    @Test
    void rechazaElDesbordeDespuesDeRedondearComoEnElExcel() {
        Product grande = producto(1, "PIZ-01", "8000.00");
        Product enElBorde = producto(2, "PIZ-02", "8000.00");
        planilla("codigo,precio\nPIZ-01,\"99.999.999,99\"\nPIZ-02,\"99.999.999,49\"\nPIZ-03,\"100.000.000,00\"\n");

        SincronizacionDePreciosResponse respuesta = servicio().sincronizar(1L).getFirst();

        assertThat(respuesta.filasInvalidas()).containsExactly(2, 4);
        assertThat(grande.getPrice()).isEqualByComparingTo("8000.00");
        assertThat(enElBorde.getPrice()).isEqualByComparingTo("99999999.00");
    }

    @Test
    void alVencerSinVariableRegistraElErrorYActualizaLaSiguientePlanilla() {
        var norte = Proveedor.builder().id(2L).nombre("Norte").urlDePlanilla("https://norte.test/p").build();
        var sur = Proveedor.builder().id(3L).nombre("Sur").urlDePlanilla("https://sur.test/p").build();
        var a = producto(10L, "ABC", "100");
        var b = producto(11L, "ABC", "200");
        a.setProveedor(norte);
        b.setProveedor(sur);
        when(proveedores.findAllByOrderByNombreAsc()).thenReturn(List.of(norte, sur));
        when(descarga.descargar(norte.getUrlDePlanilla())).thenThrow(new IllegalStateException("Sin conexión"));
        when(descarga.descargar(sur.getUrlDePlanilla())).thenReturn("codigo,precio\nABC,350\n");
        when(productRepository.findByProveedorIdAndCodeIsNotNull(3L)).thenReturn(List.of(b));
        var servicio = new SincronizacionDePreciosServiceImpl(productRepository, descarga,
                new PropiedadesDePlanillaDePrecios(null, VIGENCIA), reloj, proveedores,
                org.springframework.transaction.support.TransactionOperations.withoutTransaction());

        servicio.sincronizarSiVencio();

        verify(descarga).descargar(norte.getUrlDePlanilla());
        verify(descarga).descargar(sur.getUrlDePlanilla());
        assertThat(registro.list).extracting(ILoggingEvent::getLevel).containsAnyOf(Level.WARN, Level.ERROR);
        assertThat(a.getPrice()).isEqualByComparingTo("100");
        assertThat(b.getPrice()).isEqualByComparingTo("350");
    }

    @Test
    void alBorrarLaPlanillaDelPrincipalNoUsaLaVariableComoRespaldo() {
        assertThatThrownBy(() -> servicioConUrl(URL).sincronizar(1L))
                .isInstanceOf(com.catalogo.api.exception.ProveedorSinPlanillaException.class);
        verify(descarga, never()).descargar(any());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void unaSincronizacionManualNoSeSuperponeConOtraManualONacidaPorVencimiento(boolean automatica)
            throws Exception {
        var servicio = servicio();
        var primera = new java.util.concurrent.CountDownLatch(1);
        var segunda = new java.util.concurrent.CountDownLatch(1);
        var liberar = new java.util.concurrent.CountDownLatch(1);
        when(descarga.descargar(URL)).thenAnswer(llamada -> {
            primera.countDown();
            liberar.await(5, TimeUnit.SECONDS);
            return "codigo,precio\nABC,100\n";
        }).thenAnswer(llamada -> {
            segunda.countDown();
            return "codigo,precio\nABC,200\n";
        });
        try (var tareas = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            var inicio = tareas.submit(() -> {
                if (automatica) {
                    servicio.sincronizarSiVencio();
                } else {
                    servicio.sincronizar(1L);
                }
            });
            try {
                assertThat(primera.await(2, TimeUnit.SECONDS)).isTrue();
                var intento = new java.util.concurrent.CountDownLatch(1);
                tareas.submit(() -> {
                    intento.countDown();
                    return servicio.sincronizar(1L);
                });
                assertThat(intento.await(2, TimeUnit.SECONDS)).isTrue();
                assertThat(segunda.await(500, TimeUnit.MILLISECONDS)).isFalse();
            } finally {
                liberar.countDown();
                inicio.get(3, TimeUnit.SECONDS);
            }
        }
    }

    @Test
    void alArrancarCopiaLaUrlSiElProveedorInicialNoTienePlanilla() throws NoSuchMethodException {
        var escucha = SincronizacionDePreciosServiceImpl.class
                .getMethod("copiarPlanillaInicial")
                .getAnnotation(org.springframework.context.event.EventListener.class);
        assertThat(escucha).isNotNull();
        assertThat(escucha.value()).containsExactly(org.springframework.boot.context.event.ApplicationReadyEvent.class);

        var inicial = Proveedor.builder().id(1L).nombre("Principal").build();
        when(proveedores.findById(1L)).thenReturn(java.util.Optional.of(inicial));

        servicioConUrl(URL).copiarPlanillaInicial();

        assertThat(inicial.getUrlDePlanilla()).isEqualTo(URL);
    }

    @Test
    void alArrancarNoPisaLaPlanillaSiElProveedorInicialYaTieneUna() {
        var inicial = Proveedor.builder().id(1L).nombre("Principal").urlDePlanilla("https://propia.test/lista").build();
        when(proveedores.findById(1L)).thenReturn(java.util.Optional.of(inicial));

        servicioConUrl(URL).copiarPlanillaInicial();

        assertThat(inicial.getUrlDePlanilla()).isEqualTo("https://propia.test/lista");
    }
}
