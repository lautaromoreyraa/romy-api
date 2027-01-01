package com.catalogo.api.service.pedido.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.catalogo.api.domain.Category;
import com.catalogo.api.domain.LineaDePedido;
import com.catalogo.api.domain.Pedido;
import com.catalogo.api.domain.Product;
import com.catalogo.api.domain.ProductVariant;
import com.catalogo.api.dto.request.ConfirmacionDePedidoRequest;
import com.catalogo.api.dto.request.LineaDePedidoRequest;
import com.catalogo.api.dto.request.LineaQueQuedaRequest;
import com.catalogo.api.dto.request.PedidoRequest;
import com.catalogo.api.dto.response.PedidoAdminResponse;
import com.catalogo.api.dto.response.PedidoCreadoResponse;
import com.catalogo.api.dto.response.PedidoPublicoResponse;
import com.catalogo.api.dto.response.PedidoResumenResponse;
import com.catalogo.api.enumeration.EstadoDePedido;
import com.catalogo.api.enumeration.FormaDeEntrega;
import com.catalogo.api.exception.CampoInvalidoException;
import com.catalogo.api.exception.ConflictException;
import com.catalogo.api.exception.DemasiadosIntentosException;
import com.catalogo.api.exception.InvalidReferenceException;
import com.catalogo.api.exception.MercadoPagoException;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.exception.VerificacionHumanaException;
import com.catalogo.api.fixture.RelojDePrueba;
import com.catalogo.api.mapper.pedido.impl.PedidoMapperImpl;
import com.catalogo.api.repository.PedidoRepository;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
import com.catalogo.api.service.aviso.AvisoService;
import com.catalogo.api.service.mercadoPago.MercadoPagoService;
import com.catalogo.api.service.mercadoPago.PreferenciaDePago;
import com.catalogo.api.service.pedido.LimiteDePedidosService;
import com.catalogo.api.util.TelefonoUtil;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;

@ExtendWith(MockitoExtension.class)
class PedidoServiceImplTest {

    private static final Instant AHORA = Instant.parse("2026-12-01T15:00:00Z");
    private static final String IP = "203.0.113.7";
    private static final String TURNSTILE = "turnstile-token";
    private static final Long NUMERO = 123L;
    private static final String ID_PUBLICO = "0f8fad5b-d9cb-469f-a165-70867728950e";
    private static final String LINK = "https://www.mercadopago.com.ar/checkout/v1/redirect?pref_id=pref-123";
    private static final Double LATITUD_EN_LA_ZONA = -27.4513;
    private static final Double LONGITUD_EN_LA_ZONA = -58.9867;
    private static final String ELEGI_DE_LA_LISTA = "Elegí tu dirección de la lista de sugerencias.";
    private static final String FUERA_DE_LA_ZONA = "Por ahora sólo enviamos dentro del Gran Resistencia.";
    private static final String ESCRIBI_LA_DIRECCION = "Escribí la dirección de entrega.";
    private static final String FUERA_DEL_CATALOGO = "Uno de los productos ya no está en el catálogo.";

    @Mock
    private PedidoRepository pedidoRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private LimiteDePedidosService limiteDePedidos;

    @Mock
    private VerificacionHumanaService verificacionHumana;

    @Mock
    private MercadoPagoService mercadoPago;

    @Mock
    private AvisoService avisos;

    private final RelojDePrueba reloj = new RelojDePrueba(AHORA);
    private PedidoServiceImpl servicio;

    private static final Category LIBRERIA = Category.builder().id(1L).name("Librería").displayOrder(0).active(true).build();

    @BeforeEach
    void setUp() {
        servicio = new PedidoServiceImpl(pedidoRepository, productRepository, new PedidoMapperImpl(),
                limiteDePedidos, verificacionHumana, mercadoPago, avisos, reloj);
        lenient().when(pedidoRepository.save(any(Pedido.class))).thenAnswer(invocacion -> numerar(invocacion.getArgument(0)));
        lenient().when(pedidoRepository.saveAndFlush(any(Pedido.class))).thenAnswer(invocacion -> numerar(invocacion.getArgument(0)));
        lenient().when(productRepository.findByIdWithVariants(anyLong())).thenReturn(Optional.empty());
        lenient().when(pedidoRepository.findConLineas(anyLong())).thenReturn(Optional.empty());
        lenient().when(pedidoRepository.findConLineasPorIdPublico(anyString())).thenReturn(Optional.empty());
        lenient().when(mercadoPago.configurado()).thenReturn(true);
        lenient().when(mercadoPago.crearPreferencia(any(Pedido.class))).thenReturn(new PreferenciaDePago("pref-123", LINK));
        catalogo();
    }

    private static Pedido numerar(Pedido pedido) {
        if (pedido.getNumero() == null) {
            pedido.setNumero(NUMERO);
        }
        return pedido;
    }

    private static Product producto(Long id, String nombre, String precio, boolean activo, boolean sinStock, String codigo) {
        Product producto = Product.builder().id(id).code(codigo).category(LIBRERIA).name(nombre)
                .price(new BigDecimal(precio)).active(activo).sinStock(sinStock).displayOrder(0).build();
        producto.setVariants(new ArrayList<>());
        return producto;
    }

    private static void variante(Product producto, Long id, String nombre, String precio, boolean activa) {
        producto.getVariants().add(ProductVariant.builder().id(id).product(producto).name(nombre)
                .price(new BigDecimal(precio)).active(activa).build());
    }

    private void catalogo() {
        Product cuaderno = producto(10L, "Cuaderno", "2000.00", true, false, "CUA-1");
        variante(cuaderno, 100L, "Tapa dura", "500.00", true);
        variante(cuaderno, 101L, "Rayado", "300.00", true);
        variante(cuaderno, 102L, "Discontinuada", "100.00", false);
        Product lapiz = producto(11L, "Lápiz", "300.00", true, false, null);
        Product inactivo = producto(12L, "Goma vieja", "150.00", false, false, null);
        Product agotado = producto(13L, "Resma A4", "9000.00", true, true, null);
        Product goma = producto(14L, "Goma", "400.00", true, false, null);
        variante(goma, 140L, "Azul", "50.00", true);
        for (Product producto : List.of(cuaderno, lapiz, inactivo, agotado, goma)) {
            lenient().when(productRepository.findByIdWithVariants(producto.getId())).thenReturn(Optional.of(producto));
        }
    }

    private static PedidoRequest pedido(FormaDeEntrega forma, String direccion, LineaDePedidoRequest... lineas) {
        boolean envio = forma == FormaDeEntrega.ENVIO;
        return pedidoEn(forma, direccion, envio ? LATITUD_EN_LA_ZONA : null, envio ? LONGITUD_EN_LA_ZONA : null, lineas);
    }

    private static PedidoRequest pedidoEn(FormaDeEntrega forma, String direccion, Double latitud, Double longitud,
                                          LineaDePedidoRequest... lineas) {
        return new PedidoRequest(TURNSTILE, "Ana Pérez", "0362 15 4632790", forma, direccion, "Tocar timbre",
                Arrays.asList(lineas), latitud, longitud);
    }

    private static PedidoRequest pedidoConTelefono(String telefono) {
        return new PedidoRequest(TURNSTILE, "Ana Pérez", telefono, FormaDeEntrega.RETIRO, null, null,
                List.of(new LineaDePedidoRequest(11L, null, 1)), null, null);
    }

    private static LineaDePedidoRequest linea(Long productoId, Integer cantidad, Long... varianteIds) {
        return new LineaDePedidoRequest(productoId, varianteIds.length == 0 ? null : List.of(varianteIds), cantidad);
    }

    private Pedido guardado() {
        ArgumentCaptor<Pedido> captor = ArgumentCaptor.forClass(Pedido.class);
        verify(avisos).pedidoNuevo(captor.capture());
        return captor.getValue();
    }

    private void noGuardoNiAviso() {
        verify(pedidoRepository, never()).save(any());
        verify(pedidoRepository, never()).saveAndFlush(any());
        verifyNoInteractions(avisos);
    }

    private static Pedido existente(EstadoDePedido estado, FormaDeEntrega forma) {
        Pedido pedido = Pedido.builder()
                .numero(NUMERO)
                .idPublico(ID_PUBLICO)
                .nombreDelCliente("Ana Pérez")
                .telefono("5493624632790")
                .formaDeEntrega(forma)
                .direccion(forma == FormaDeEntrega.ENVIO ? "Calle 1 123" : null)
                .latitud(forma == FormaDeEntrega.ENVIO ? new BigDecimal("-27.451300") : null)
                .longitud(forma == FormaDeEntrega.ENVIO ? new BigDecimal("-58.986700") : null)
                .nota("Tocar timbre")
                .estado(estado)
                .costoDeEnvio(BigDecimal.ZERO)
                .total(new BigDecimal("5900.00"))
                .creadoEn(AHORA.minus(Duration.ofHours(2)))
                .build();
        pedido.agregarLinea(LineaDePedido.builder().id(1001L).productoId(10L).codigo("CUA-1")
                .nombre("Cuaderno (Tapa dura)").precioUnitario(new BigDecimal("2500.00")).cantidad(2).build());
        pedido.agregarLinea(LineaDePedido.builder().id(1002L).productoId(11L)
                .nombre("Lápiz").precioUnitario(new BigDecimal("300.00")).cantidad(3).build());
        return pedido;
    }

    private Pedido enLaBase(EstadoDePedido estado, FormaDeEntrega forma) {
        Pedido pedido = existente(estado, forma);
        lenient().when(pedidoRepository.findConLineas(NUMERO)).thenReturn(Optional.of(pedido));
        lenient().when(pedidoRepository.findConLineasPorIdPublico(ID_PUBLICO)).thenReturn(Optional.of(pedido));
        return pedido;
    }

    private static ConfirmacionDePedidoRequest confirmacion(BigDecimal costoDeEnvio, LineaQueQuedaRequest... lineas) {
        return new ConfirmacionDePedidoRequest(Arrays.asList(lineas), costoDeEnvio);
    }

    private static LineaQueQuedaRequest queda(Long lineaId, Integer cantidad) {
        return new LineaQueQuedaRequest(lineaId, cantidad);
    }

    @Test
    void crearPrimeroRegistraElLimiteDespuesVerificaTurnstileYRecienAhiMiraLosProductos() {
        servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(11L, 1)), IP);

        InOrder orden = inOrder(limiteDePedidos, verificacionHumana, productRepository);
        orden.verify(limiteDePedidos).registrar(IP);
        orden.verify(verificacionHumana).verificar(TURNSTILE, IP, "pedido");
        orden.verify(productRepository).findByIdWithVariants(11L);
    }

    @Test
    void conElLimiteSuperadoRechazaSinMirarTurnstileNiGuardar() {
        doThrow(DemasiadosIntentosException.class).when(limiteDePedidos).registrar(IP);

        assertThatThrownBy(() -> servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(11L, 1)), IP))
                .isInstanceOf(DemasiadosIntentosException.class);

        verifyNoInteractions(verificacionHumana, productRepository, pedidoRepository, avisos);
    }

    @Test
    void siTurnstileFallaRechazaSinGuardarPeroElIntentoYaContoParaElLimite() {
        doThrow(VerificacionHumanaException.class).when(verificacionHumana).verificar(TURNSTILE, IP, "pedido");

        assertThatThrownBy(() -> servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(11L, 1)), IP))
                .isInstanceOf(VerificacionHumanaException.class);

        verify(limiteDePedidos).registrar(IP);
        verifyNoInteractions(productRepository, pedidoRepository, avisos);
    }

    @Test
    void elPrecioLoPoneElServidorSumandoElPrecioBaseYLasVariantesElegidas() {
        servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(10L, 2, 100L, 101L)), IP);

        LineaDePedido linea = guardado().getLineas().getFirst();
        assertThat(linea.getPrecioUnitario()).isEqualByComparingTo("2800.00");
        assertThat(linea.getCantidad()).isEqualTo(2);
        assertThat(linea.getProductoId()).isEqualTo(10L);
    }

    @Test
    void elNombreDeLaLineaEsElProductoConSusVariantesEntreParentesisSeparadasPorComa() {
        servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(10L, 1, 100L, 101L)), IP);

        assertThat(guardado().getLineas().getFirst().getNombre()).isEqualTo("Cuaderno (Tapa dura, Rayado)");
    }

    @Test
    void unaLineaSinVariantesLlevaSoloElNombreYElPrecioBase() {
        servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(11L, 3)), IP);

        LineaDePedido linea = guardado().getLineas().getFirst();
        assertThat(linea.getNombre()).isEqualTo("Lápiz");
        assertThat(linea.getPrecioUnitario()).isEqualByComparingTo("300.00");
    }

    @Test
    void laLineaGuardaElCodigoDelProducto() {
        servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(10L, 1)), IP);

        assertThat(guardado().getLineas().getFirst().getCodigo()).isEqualTo("CUA-1");
    }

    @Test
    void elTotalEsLaSumaDePrecioUnitarioPorCantidadDeCadaLinea() {
        PedidoCreadoResponse respuesta = servicio.crear(
                pedido(FormaDeEntrega.RETIRO, null, linea(10L, 2, 100L), linea(11L, 3)), IP);

        assertThat(respuesta.total()).isEqualByComparingTo("5900.00");
        assertThat(guardado().getTotal()).isEqualByComparingTo("5900.00");
    }

    @Test
    void respondeElNumeroYUnIdentificadorPublicoQueEsUnUuid() {
        PedidoCreadoResponse respuesta = servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(11L, 1)), IP);

        assertThat(respuesta.numero()).isEqualTo(NUMERO);
        assertThat(respuesta.idPublico()).hasSize(36);
        assertThat(UUID.fromString(respuesta.idPublico()).toString()).isEqualTo(respuesta.idPublico());
        assertThat(guardado().getIdPublico()).isEqualTo(respuesta.idPublico());
    }

    @Test
    void dosPedidosTienenIdentificadoresPublicosDistintos() {
        PedidoCreadoResponse primero = servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(11L, 1)), IP);
        PedidoCreadoResponse segundo = servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(11L, 1)), IP);

        assertThat(primero.idPublico()).isNotEqualTo(segundo.idPublico());
    }

    @Test
    void elPedidoNuevoQuedaEnEstadoNuevoSinCostoDeEnvio() {
        servicio.crear(pedido(FormaDeEntrega.ENVIO, "Calle 1 123", linea(11L, 1)), IP);

        Pedido pedido = guardado();
        assertThat(pedido.getEstado()).isEqualTo(EstadoDePedido.NUEVO);
        assertThat(pedido.getCostoDeEnvio()).isEqualByComparingTo("0");
        assertThat(pedido.getLinkDePago()).isNull();
    }

    @Test
    void guardaElTelefonoNormalizado() {
        servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(11L, 1)), IP);

        assertThat(guardado().getTelefono()).isEqualTo("5493624632790");
    }

    @Test
    void guardaElNombreDelClienteYLaNota() {
        servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(11L, 1)), IP);

        Pedido pedido = guardado();
        assertThat(pedido.getNombreDelCliente()).isEqualTo("Ana Pérez");
        assertThat(pedido.getNota()).isEqualTo("Tocar timbre");
    }

    @Test
    void conEnvioGuardaLaDireccion() {
        servicio.crear(pedido(FormaDeEntrega.ENVIO, "Calle 1 123", linea(11L, 1)), IP);

        Pedido pedido = guardado();
        assertThat(pedido.getFormaDeEntrega()).isEqualTo(FormaDeEntrega.ENVIO);
        assertThat(pedido.getDireccion()).isEqualTo("Calle 1 123");
    }

    @Test
    void conRetiroLaDireccionSeDescarta() {
        servicio.crear(pedido(FormaDeEntrega.RETIRO, "Calle 1 123", linea(11L, 1)), IP);

        assertThat(guardado().getDireccion()).isNull();
    }

    @Test
    void avisaDelPedidoNuevoConElPedidoGuardado() {
        servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(11L, 1)), IP);

        Pedido avisado = guardado();
        assertThat(avisado.getNumero()).isEqualTo(NUMERO);
        verify(avisos, never()).pedidoPagado(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"123", "abc", "36241234567"})
    void unTelefonoQueNoSePuedeNormalizarEsUnErrorDelCampoTelefonoYNoGuarda(String telefono) {
        assertThatThrownBy(() -> servicio.crear(pedidoConTelefono(telefono), IP))
                .isInstanceOfSatisfying(CampoInvalidoException.class,
                        error -> assertThat(error.getCampo()).isEqualTo("telefono"));

        noGuardoNiAviso();
    }

    @ParameterizedTest
    @ValueSource(strings = {"362 4111111", "11 51234567", "351 9876543", "361 4582937", "3756 123456", "3756 456789", "362 4123456", "200 4123456"})
    void unCelularDeRellenoOConCaracteristicaInexistenteDaElMismoErrorDelCampoTelefono(String telefono) {
        assertThatThrownBy(() -> servicio.crear(pedidoConTelefono(telefono), IP))
                .isInstanceOfSatisfying(CampoInvalidoException.class, error -> {
                    assertThat(error.getCampo()).isEqualTo("telefono");
                    assertThat(error.getMessage())
                            .startsWith("Escribí un celular argentino con la característica, por ejemplo ");
                });

        noGuardoNiAviso();
    }

    @Test
    void elCelularDelEjemploDelMensajeDeErrorEsUnCelularQueLaApiAcepta() {
        String ejemplo = mensajeDelCampoTelefono().replaceAll(".*por ejemplo ", "").replaceAll("\\.$", "");

        assertThat(TelefonoUtil.normalizar(ejemplo)).isPresent();
    }

    private String mensajeDelCampoTelefono() {
        try {
            servicio.crear(pedidoConTelefono("362 4111111"), IP);
        } catch (CampoInvalidoException error) {
            return error.getMessage();
        }
        throw new AssertionError("Un celular de relleno tendría que rechazarse");
    }

    @Test
    void unPedidoConElCelularDelEjemploSeGuardaNormalizado() {
        servicio.crear(pedidoConTelefono("3624632790"), IP);

        assertThat(guardado().getTelefono()).isEqualTo("5493624632790");
    }

    @Test
    void elTelefonoSeValidaDespuesDelLimiteYDeTurnstile() {
        assertThatThrownBy(() -> servicio.crear(pedidoConTelefono("123"), IP))
                .isInstanceOf(CampoInvalidoException.class);

        verify(limiteDePedidos).registrar(IP);
        verify(verificacionHumana).verificar(TURNSTILE, IP, "pedido");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void conEnvioUnaDireccionEnBlancoEsUnErrorDelCampoDireccion(String direccion) {
        assertThatThrownBy(() -> servicio.crear(pedido(FormaDeEntrega.ENVIO, direccion, linea(11L, 1)), IP))
                .isInstanceOfSatisfying(CampoInvalidoException.class,
                        error -> assertThat(error.getCampo()).isEqualTo("direccion"));

        noGuardoNiAviso();
    }

    @Test
    void conEnvioSinDireccionEsUnErrorDelCampoDireccion() {
        assertThatThrownBy(() -> servicio.crear(pedido(FormaDeEntrega.ENVIO, null, linea(11L, 1)), IP))
                .isInstanceOfSatisfying(CampoInvalidoException.class,
                        error -> assertThat(error.getCampo()).isEqualTo("direccion"));

        noGuardoNiAviso();
    }

    private void rechazaPorDireccion(PedidoRequest request, String mensaje) {
        assertThatThrownBy(() -> servicio.crear(request, IP))
                .isInstanceOfSatisfying(CampoInvalidoException.class, error -> {
                    assertThat(error.getCampo()).isEqualTo("direccion");
                    assertThat(error.getMessage()).isEqualTo(mensaje);
                });
        noGuardoNiAviso();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void conEnvioUnaDireccionEnBlancoConCoordenadasValidasSigueDandoElErrorDeEscribirLaDireccion(String direccion) {
        rechazaPorDireccion(pedidoEn(FormaDeEntrega.ENVIO, direccion, LATITUD_EN_LA_ZONA, LONGITUD_EN_LA_ZONA,
                linea(11L, 1)), ESCRIBI_LA_DIRECCION);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void conEnvioUnaDireccionEnBlancoYSinCoordenadasDaPrimeroElErrorDeEscribirLaDireccion(String direccion) {
        rechazaPorDireccion(pedidoEn(FormaDeEntrega.ENVIO, direccion, null, null, linea(11L, 1)), ESCRIBI_LA_DIRECCION);
    }

    @Test
    void conEnvioSinDireccionYSinCoordenadasDaPrimeroElErrorDeEscribirLaDireccion() {
        rechazaPorDireccion(pedidoEn(FormaDeEntrega.ENVIO, null, null, null, linea(11L, 1)), ESCRIBI_LA_DIRECCION);
    }

    @Test
    void conEnvioSinLatitudPideElegirLaDireccionDeLaListaDeSugerencias() {
        rechazaPorDireccion(pedidoEn(FormaDeEntrega.ENVIO, "Av. Sarmiento 1234", null, LONGITUD_EN_LA_ZONA,
                linea(11L, 1)), ELEGI_DE_LA_LISTA);
    }

    @Test
    void conEnvioSinLongitudPideElegirLaDireccionDeLaListaDeSugerencias() {
        rechazaPorDireccion(pedidoEn(FormaDeEntrega.ENVIO, "Av. Sarmiento 1234", LATITUD_EN_LA_ZONA, null,
                linea(11L, 1)), ELEGI_DE_LA_LISTA);
    }

    @Test
    void conEnvioSinLatitudNiLongitudPideElegirLaDireccionDeLaListaDeSugerencias() {
        rechazaPorDireccion(pedidoEn(FormaDeEntrega.ENVIO, "Av. Sarmiento 1234", null, null,
                linea(11L, 1)), ELEGI_DE_LA_LISTA);
    }

    @ParameterizedTest
    @CsvSource({
            "-27.4692, -58.8306",
            "-34.6037, -58.3816",
            "-27.5601, -58.97",
            "-27.46, -58.8599"
    })
    void conEnvioYCoordenadasFueraDelGranResistenciaRechazaElPedido(double latitud, double longitud) {
        rechazaPorDireccion(pedidoEn(FormaDeEntrega.ENVIO, "Av. Sarmiento 1234", latitud, longitud,
                linea(11L, 1)), FUERA_DE_LA_ZONA);
    }

    @Test
    void conEnvioYCoordenadasNaNRechazaElPedidoPorEstarFueraDeLaZona() {
        rechazaPorDireccion(pedidoEn(FormaDeEntrega.ENVIO, "Av. Sarmiento 1234", Double.NaN, Double.NaN,
                linea(11L, 1)), FUERA_DE_LA_ZONA);
    }

    @Test
    void lasCoordenadasSeValidanDespuesDelLimiteYDeTurnstile() {
        assertThatThrownBy(() -> servicio.crear(pedidoEn(FormaDeEntrega.ENVIO, "Av. Sarmiento 1234", null, null,
                        linea(11L, 1)), IP))
                .isInstanceOf(CampoInvalidoException.class);

        verify(limiteDePedidos).registrar(IP);
        verify(verificacionHumana).verificar(TURNSTILE, IP, "pedido");
    }

    @Test
    void conEnvioYCoordenadasValidasGuardaLaLatitudYLaLongitud() {
        servicio.crear(pedidoEn(FormaDeEntrega.ENVIO, "Av. Sarmiento 1234", LATITUD_EN_LA_ZONA, LONGITUD_EN_LA_ZONA,
                linea(11L, 1)), IP);

        Pedido pedido = guardado();
        assertThat(pedido.getLatitud()).isEqualByComparingTo("-27.4513");
        assertThat(pedido.getLongitud()).isEqualByComparingTo("-58.9867");
    }

    @Test
    void conEnvioEnLaEsquinaDeLaZonaAceptaYGuardaLasCoordenadas() {
        servicio.crear(pedidoEn(FormaDeEntrega.ENVIO, "Ruta 11 km 1000", -27.56, -59.08, linea(11L, 1)), IP);

        Pedido pedido = guardado();
        assertThat(pedido.getLatitud()).isEqualByComparingTo("-27.56");
        assertThat(pedido.getLongitud()).isEqualByComparingTo("-59.08");
    }

    @Test
    void conEnvioLasCoordenadasSeGuardanRedondeadasASeisDecimales() {
        servicio.crear(pedidoEn(FormaDeEntrega.ENVIO, "Av. Sarmiento 1234", -27.45134567, -58.98672345,
                linea(11L, 1)), IP);

        Pedido pedido = guardado();
        assertThat(pedido.getLatitud()).isEqualTo(new BigDecimal("-27.451346"));
        assertThat(pedido.getLongitud()).isEqualTo(new BigDecimal("-58.986723"));
    }

    @Test
    void conRetiroLasCoordenadasSeIgnoranYQuedanNulas() {
        servicio.crear(pedidoEn(FormaDeEntrega.RETIRO, null, LATITUD_EN_LA_ZONA, LONGITUD_EN_LA_ZONA, linea(11L, 1)), IP);

        Pedido pedido = guardado();
        assertThat(pedido.getLatitud()).isNull();
        assertThat(pedido.getLongitud()).isNull();
    }

    @Test
    void conRetiroUnasCoordenadasFueraDeLaZonaNoRechazanElPedidoYQuedanNulas() {
        servicio.crear(pedidoEn(FormaDeEntrega.RETIRO, null, -34.6037, -58.3816, linea(11L, 1)), IP);

        Pedido pedido = guardado();
        assertThat(pedido.getLatitud()).isNull();
        assertThat(pedido.getLongitud()).isNull();
    }

    @Test
    void conRetiroSinCoordenadasElPedidoSeGuardaIgual() {
        servicio.crear(pedidoEn(FormaDeEntrega.RETIRO, null, null, null, linea(11L, 1)), IP);

        Pedido pedido = guardado();
        assertThat(pedido.getLatitud()).isNull();
        assertThat(pedido.getLongitud()).isNull();
    }

    @Test
    void unProductoInexistenteRechazaElPedidoSinNombrarNiElNombreNiElId() {
        assertThatThrownBy(() -> servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(999L, 1)), IP))
                .isInstanceOf(InvalidReferenceException.class)
                .hasMessage(FUERA_DEL_CATALOGO);

        noGuardoNiAviso();
    }

    @Test
    void unProductoInactivoRechazaElPedidoSinNombrarNiElNombreNiElId() {
        assertThatThrownBy(() -> servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(12L, 1)), IP))
                .isInstanceOf(InvalidReferenceException.class)
                .hasMessage(FUERA_DEL_CATALOGO);

        noGuardoNiAviso();
    }

    @Test
    void unProductoInactivoYUnoInexistenteDanElMismoError() {
        Throwable inexistente = catchThrowable(
                () -> servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(999L, 1)), IP));
        Throwable inactivo = catchThrowable(
                () -> servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(12L, 1)), IP));

        assertThat(inactivo).isNotNull().hasSameClassAs(inexistente);
        assertThat(inactivo.getMessage()).isEqualTo(inexistente.getMessage());
        assertThat(inactivo.getMessage()).doesNotContain("Goma vieja", "12", "999");
    }

    @Test
    void unProductoSinStockRechazaElPedidoDiciendoSinStockYElNombre() {
        assertThatThrownBy(() -> servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(13L, 1)), IP))
                .isInstanceOf(InvalidReferenceException.class)
                .hasMessageContaining("sin stock")
                .hasMessageContaining("Resma A4");

        noGuardoNiAviso();
    }

    @Test
    void unaVarianteDeOtroProductoRechazaElPedido() {
        assertThatThrownBy(() -> servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(10L, 1, 140L)), IP))
                .isInstanceOfSatisfying(InvalidReferenceException.class, error -> assertThat(error.getMessage())
                        .satisfiesAnyOf(
                                mensaje -> assertThat(mensaje).contains("140"),
                                mensaje -> assertThat(mensaje).contains("Cuaderno")));

        noGuardoNiAviso();
    }

    @Test
    void unaVarianteInexistenteRechazaElPedido() {
        assertThatThrownBy(() -> servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(10L, 1, 5555L)), IP))
                .isInstanceOf(InvalidReferenceException.class);

        noGuardoNiAviso();
    }

    @Test
    void unaVarianteInactivaRechazaElPedido() {
        assertThatThrownBy(() -> servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(10L, 1, 102L)), IP))
                .isInstanceOf(InvalidReferenceException.class);

        noGuardoNiAviso();
    }

    @Test
    void unaLineaInvalidaEntreOtrasValidasRechazaTodoElPedido() {
        assertThatThrownBy(() -> servicio.crear(
                        pedido(FormaDeEntrega.RETIRO, null, linea(10L, 1, 100L), linea(999L, 1)), IP))
                .isInstanceOf(InvalidReferenceException.class);

        noGuardoNiAviso();
    }

    private void conVariantes(Long productoId, String nombreDelProducto, List<String> nombresDeVariantes) {
        Product producto = producto(productoId, nombreDelProducto, "1000.00", true, false, null);
        long id = productoId * 1000;
        for (String nombre : nombresDeVariantes) {
            variante(producto, id++, nombre, "10.00", true);
        }
        lenient().when(productRepository.findByIdWithVariants(productoId)).thenReturn(Optional.of(producto));
    }

    private static List<String> variantesDeVeinteLetras(int cuantas) {
        List<String> nombres = new ArrayList<>();
        for (int i = 0; i < cuantas; i++) {
            nombres.add("Variante%011dX".formatted(i));
        }
        return nombres;
    }

    private static Long[] idsDeVariantes(Long productoId, int cuantas) {
        Long[] ids = new Long[cuantas];
        for (int i = 0; i < cuantas; i++) {
            ids[i] = productoId * 1000 + i;
        }
        return ids;
    }

    @Test
    void elNombreDeUnaLineaConMuchasVariantesSeRecortaA400CaracteresTerminandoEnPuntosSuspensivos() {
        List<String> variantes = variantesDeVeinteLetras(20);
        conVariantes(20L, "Cuaderno", variantes);
        String completo = "Cuaderno (" + String.join(", ", variantes) + ")";
        assertThat(completo.length()).isGreaterThan(400);

        servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(20L, 1, idsDeVariantes(20L, 20))), IP);

        String nombre = guardado().getLineas().getFirst().getNombre();
        assertThat(nombre).hasSizeLessThanOrEqualTo(400).endsWith("…");
        assertThat(completo).startsWith(nombre.substring(0, nombre.length() - 1).strip());
        assertThat(nombre.length()).isGreaterThan(390);
    }

    @Test
    void elNombreDeUnaLineaDeExactamente400CaracteresNoSeRecorta() {
        List<String> variantes = variantesDeVeinteLetras(17);
        String base = "Cuaderno (" + String.join(", ", variantes) + ")";
        String nombreDelProducto = "C".repeat(400 - base.length() + "Cuaderno".length());
        conVariantes(21L, nombreDelProducto, variantes);
        String completo = nombreDelProducto + " (" + String.join(", ", variantes) + ")";
        assertThat(completo).hasSize(400);

        servicio.crear(pedido(FormaDeEntrega.RETIRO, null, linea(21L, 1, idsDeVariantes(21L, 17))), IP);

        assertThat(guardado().getLineas().getFirst().getNombre()).isEqualTo(completo);
    }

    @Test
    void consultarUnPedidoPublicoInexistenteDa404() {
        assertThatThrownBy(() -> servicio.consultarPublico("no-existe"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void laConsultaPublicaDeUnConfirmadoLlevaElLinkDePago() {
        Pedido pedido = enLaBase(EstadoDePedido.CONFIRMADO, FormaDeEntrega.RETIRO);
        pedido.setLinkDePago(LINK);
        pedido.setConfirmadoEn(AHORA);
        pedido.setVenceEn(AHORA.plus(Duration.ofHours(24)));

        PedidoPublicoResponse respuesta = servicio.consultarPublico(ID_PUBLICO);

        assertThat(respuesta.numero()).isEqualTo(NUMERO);
        assertThat(respuesta.estado()).isEqualTo(EstadoDePedido.CONFIRMADO);
        assertThat(respuesta.linkDePago()).isEqualTo(LINK);
        assertThat(respuesta.venceEn()).isEqualTo(AHORA.plus(Duration.ofHours(24)));
        assertThat(respuesta.total()).isEqualByComparingTo("5900.00");
        assertThat(respuesta.lineas()).hasSize(2);
    }

    @ParameterizedTest
    @EnumSource(value = EstadoDePedido.class, names = "CONFIRMADO", mode = EnumSource.Mode.EXCLUDE)
    void laConsultaPublicaSoloMuestraElLinkDePagoSiEstaConfirmado(EstadoDePedido estado) {
        Pedido pedido = enLaBase(estado, FormaDeEntrega.RETIRO);
        pedido.setLinkDePago(LINK);
        pedido.setConfirmadoEn(AHORA.minus(Duration.ofHours(1)));

        assertThat(servicio.consultarPublico(ID_PUBLICO).linkDePago()).isNull();
        assertThat(servicio.detalle(NUMERO).linkDePago()).isNull();
    }

    @Test
    void laRespuestaPublicaNoTieneNombreTelefonoDireccionNiNota() {
        List<String> componentes = Arrays.stream(PedidoPublicoResponse.class.getRecordComponents())
                .map(RecordComponent::getName)
                .toList();

        assertThat(componentes).doesNotContain("nombre", "nombreDelCliente", "telefono", "direccion", "nota", "idPublico");
    }

    @Test
    void listarPasaElEstadoPedidoAlRepositorioYDevuelveLosResumenes() {
        Pedido pedido = existente(EstadoDePedido.NUEVO, FormaDeEntrega.ENVIO);
        when(pedidoRepository.listar(EstadoDePedido.NUEVO)).thenReturn(List.of(pedido));

        List<PedidoResumenResponse> lista = servicio.listar(EstadoDePedido.NUEVO);

        assertThat(lista).singleElement().satisfies(resumen -> {
            assertThat(resumen.numero()).isEqualTo(NUMERO);
            assertThat(resumen.estado()).isEqualTo(EstadoDePedido.NUEVO);
            assertThat(resumen.nombreDelCliente()).isEqualTo("Ana Pérez");
            assertThat(resumen.formaDeEntrega()).isEqualTo(FormaDeEntrega.ENVIO);
            assertThat(resumen.total()).isEqualByComparingTo("5900.00");
        });
    }

    @Test
    void elDetalleDeUnEnvioMuestraLaLatitudYLaLongitud() {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.ENVIO);

        PedidoAdminResponse detalle = servicio.detalle(NUMERO);

        assertThat(detalle.latitud()).isEqualByComparingTo("-27.4513");
        assertThat(detalle.longitud()).isEqualByComparingTo("-58.9867");
    }

    @Test
    void elDetalleDeUnRetiroTieneLatitudYLongitudNulas() {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.RETIRO);

        PedidoAdminResponse detalle = servicio.detalle(NUMERO);

        assertThat(detalle.latitud()).isNull();
        assertThat(detalle.longitud()).isNull();
    }

    @Test
    void laRespuestaPublicaNoTieneLatitudNiLongitud() {
        List<String> componentes = Arrays.stream(PedidoPublicoResponse.class.getRecordComponents())
                .map(RecordComponent::getName)
                .toList();

        assertThat(componentes).doesNotContain("latitud", "longitud");
    }

    @Test
    void elDetalleDeUnNumeroInexistenteDa404() {
        assertThatThrownBy(() -> servicio.detalle(999L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void elDetalleMuestraLosDatosDelClienteYLasLineasConPrecioCongeladoYSubtotal() {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.ENVIO);

        PedidoAdminResponse detalle = servicio.detalle(NUMERO);

        assertThat(detalle.idPublico()).isEqualTo(ID_PUBLICO);
        assertThat(detalle.nombreDelCliente()).isEqualTo("Ana Pérez");
        assertThat(detalle.telefono()).isEqualTo("5493624632790");
        assertThat(detalle.direccion()).isEqualTo("Calle 1 123");
        assertThat(detalle.nota()).isEqualTo("Tocar timbre");
        assertThat(detalle.lineas()).hasSize(2);
        assertThat(detalle.lineas().getFirst().id()).isEqualTo(1001L);
        assertThat(detalle.lineas().getFirst().precioUnitario()).isEqualByComparingTo("2500.00");
        assertThat(detalle.lineas().getFirst().subtotal()).isEqualByComparingTo("5000.00");
        assertThat(detalle.total()).isEqualByComparingTo("5900.00");
    }

    @Test
    void confirmarUnNumeroInexistenteDa404() {
        assertThatThrownBy(() -> servicio.confirmar(999L, confirmacion(null, queda(1001L, 1))))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @ParameterizedTest
    @EnumSource(value = EstadoDePedido.class, names = "NUEVO", mode = EnumSource.Mode.EXCLUDE)
    void soloSePuedeConfirmarUnPedidoNuevo(EstadoDePedido estado) {
        enLaBase(estado, FormaDeEntrega.RETIRO);

        assertThatThrownBy(() -> servicio.confirmar(NUMERO, confirmacion(null, queda(1001L, 1))))
                .isInstanceOf(ConflictException.class);

        verify(mercadoPago, never()).crearPreferencia(any());
    }

    @Test
    void confirmarPasaAConfirmadoYGuardaElLinkDePago() {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.RETIRO);

        PedidoAdminResponse respuesta = servicio.confirmar(NUMERO, confirmacion(null, queda(1001L, 2), queda(1002L, 3)));

        assertThat(respuesta.estado()).isEqualTo(EstadoDePedido.CONFIRMADO);
        assertThat(respuesta.linkDePago()).isEqualTo(LINK);
        assertThat(respuesta.confirmadoEn()).isEqualTo(AHORA);
    }

    @Test
    void confirmarGuardaElIdDeLaPreferenciaEnElPedido() {
        Pedido pedido = enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.RETIRO);

        servicio.confirmar(NUMERO, confirmacion(null, queda(1001L, 2)));

        assertThat(pedido.getPreferenciaId()).isEqualTo("pref-123");
        assertThat(pedido.getLinkDePago()).isEqualTo(LINK);
    }

    @Test
    void confirmarDejaElPedidoVenciendoALas24Horas() {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.RETIRO);

        PedidoAdminResponse respuesta = servicio.confirmar(NUMERO, confirmacion(null, queda(1001L, 2)));

        assertThat(respuesta.venceEn()).isEqualTo(AHORA.plus(Duration.ofHours(24)));
    }

    @Test
    void lasLineasQueNoVienenEnLaConfirmacionSeBorran() {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.RETIRO);

        PedidoAdminResponse respuesta = servicio.confirmar(NUMERO, confirmacion(null, queda(1001L, 2)));

        assertThat(respuesta.lineas()).singleElement().satisfies(linea -> {
            assertThat(linea.id()).isEqualTo(1001L);
            assertThat(linea.cantidad()).isEqualTo(2);
        });
    }

    @Test
    void sePuedeBajarLaCantidadDeUnaLinea() {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.RETIRO);

        PedidoAdminResponse respuesta = servicio.confirmar(NUMERO, confirmacion(null, queda(1001L, 1), queda(1002L, 3)));

        assertThat(respuesta.lineas()).filteredOn(linea -> linea.id().equals(1001L))
                .singleElement().satisfies(linea -> assertThat(linea.cantidad()).isEqualTo(1));
    }

    @Test
    void elTotalSeRecalculaConLoQueQuedaMasElEnvio() {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.ENVIO);

        PedidoAdminResponse respuesta = servicio.confirmar(NUMERO, confirmacion(new BigDecimal("1500"), queda(1001L, 1)));

        assertThat(respuesta.costoDeEnvio()).isEqualByComparingTo("1500");
        assertThat(respuesta.total()).isEqualByComparingTo("4000.00");
    }

    @Test
    void elCostoDeEnvioYElTotalSeGuardanConDosDecimales() {
        Pedido pedido = enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.ENVIO);

        servicio.confirmar(NUMERO, confirmacion(new BigDecimal("1500.126"), queda(1001L, 1)));

        assertThat(pedido.getCostoDeEnvio()).isEqualTo(new BigDecimal("1500.13"));
        assertThat(pedido.getTotal()).isEqualTo(new BigDecimal("4000.13"));
    }

    @Test
    void laPreferenciaSeCreaConElCostoDeEnvioYElTotalYaRedondeadosADosDecimales() {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.ENVIO);
        AtomicReference<BigDecimal> envioAlCrear = new AtomicReference<>();
        AtomicReference<BigDecimal> totalAlCrear = new AtomicReference<>();
        when(mercadoPago.crearPreferencia(any(Pedido.class))).thenAnswer(invocacion -> {
            Pedido pedido = invocacion.getArgument(0);
            envioAlCrear.set(pedido.getCostoDeEnvio());
            totalAlCrear.set(pedido.getTotal());
            return new PreferenciaDePago("pref-123", LINK);
        });

        servicio.confirmar(NUMERO, confirmacion(new BigDecimal("1500.126"), queda(1001L, 1)));

        assertThat(envioAlCrear.get()).isEqualTo(new BigDecimal("1500.13"));
        assertThat(totalAlCrear.get()).isEqualTo(new BigDecimal("4000.13"));
    }

    @Test
    void laPreferenciaSeCreaConLoQueQuedoElEnvioYElVencimientoYaPuestos() {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.ENVIO);
        AtomicReference<Pedido> alCrear = new AtomicReference<>();
        AtomicReference<String> estadoAlCrear = new AtomicReference<>();
        when(mercadoPago.crearPreferencia(any(Pedido.class))).thenAnswer(invocacion -> {
            Pedido pedido = invocacion.getArgument(0);
            alCrear.set(Pedido.builder()
                    .total(pedido.getTotal())
                    .costoDeEnvio(pedido.getCostoDeEnvio())
                    .venceEn(pedido.getVenceEn())
                    .idPublico(pedido.getIdPublico())
                    .lineas(new ArrayList<>(pedido.getLineas()))
                    .build());
            estadoAlCrear.set(String.valueOf(pedido.getLineas().getFirst().getCantidad()));
            return new PreferenciaDePago("pref-123", LINK);
        });

        servicio.confirmar(NUMERO, confirmacion(new BigDecimal("1500"), queda(1001L, 1)));

        Pedido visto = alCrear.get();
        assertThat(visto.getIdPublico()).isEqualTo(ID_PUBLICO);
        assertThat(visto.getLineas()).hasSize(1);
        assertThat(estadoAlCrear.get()).isEqualTo("1");
        assertThat(visto.getCostoDeEnvio()).isEqualByComparingTo("1500");
        assertThat(visto.getTotal()).isEqualByComparingTo("4000.00");
        assertThat(visto.getVenceEn()).isEqualTo(AHORA.plus(Duration.ofHours(24)));
    }

    @Test
    void conRetiroElCostoDeEnvioSeIgnoraYQuedaEnCero() {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.RETIRO);

        PedidoAdminResponse respuesta = servicio.confirmar(NUMERO, confirmacion(new BigDecimal("500"), queda(1001L, 2)));

        assertThat(respuesta.costoDeEnvio()).isEqualByComparingTo("0");
        assertThat(respuesta.total()).isEqualByComparingTo("5000.00");
    }

    @Test
    void conRetiroSePuedeConfirmarSinCostoDeEnvio() {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.RETIRO);

        PedidoAdminResponse respuesta = servicio.confirmar(NUMERO, confirmacion(null, queda(1001L, 2)));

        assertThat(respuesta.costoDeEnvio()).isEqualByComparingTo("0");
    }

    @Test
    void conEnvioElCostoDeEnvioEsObligatorio() {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.ENVIO);

        assertThatThrownBy(() -> servicio.confirmar(NUMERO, confirmacion(null, queda(1001L, 2))))
                .isInstanceOfSatisfying(CampoInvalidoException.class,
                        error -> assertThat(error.getCampo()).isEqualTo("costoDeEnvio"));

        verify(mercadoPago, never()).crearPreferencia(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "-0.01", "100000.01", "250000"})
    void conEnvioUnCostoFueraDeCeroACienMilEsUnErrorDelCampoCostoDeEnvio(String costo) {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.ENVIO);

        assertThatThrownBy(() -> servicio.confirmar(NUMERO, confirmacion(new BigDecimal(costo), queda(1001L, 2))))
                .isInstanceOfSatisfying(CampoInvalidoException.class,
                        error -> assertThat(error.getCampo()).isEqualTo("costoDeEnvio"));

        verify(mercadoPago, never()).crearPreferencia(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "100000"})
    void conEnvioCeroYCienMilSonCostosValidos(String costo) {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.ENVIO);

        PedidoAdminResponse respuesta = servicio.confirmar(NUMERO, confirmacion(new BigDecimal(costo), queda(1001L, 2)));

        assertThat(respuesta.costoDeEnvio()).isEqualByComparingTo(costo);
        assertThat(respuesta.estado()).isEqualTo(EstadoDePedido.CONFIRMADO);
    }

    @Test
    void noSePuedeSubirLaCantidadDeUnaLinea() {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.RETIRO);

        assertThatThrownBy(() -> servicio.confirmar(NUMERO, confirmacion(null, queda(1001L, 3))))
                .isInstanceOf(InvalidReferenceException.class);

        verify(mercadoPago, never()).crearPreferencia(any());
    }

    @Test
    void unaLineaQueNoEsDelPedidoNoSePuedeConfirmar() {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.RETIRO);

        assertThatThrownBy(() -> servicio.confirmar(NUMERO, confirmacion(null, queda(1001L, 1), queda(9999L, 1))))
                .isInstanceOf(InvalidReferenceException.class);

        verify(mercadoPago, never()).crearPreferencia(any());
    }

    @Test
    void sinMercadoPagoConfiguradoConfirmarDa409YElPedidoSigueNuevoConSusLineas() {
        Pedido pedido = enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.RETIRO);
        when(mercadoPago.configurado()).thenReturn(false);

        assertThatThrownBy(() -> servicio.confirmar(NUMERO, confirmacion(null, queda(1001L, 1))))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Mercado Pago no está configurado");

        assertThat(pedido.getEstado()).isEqualTo(EstadoDePedido.NUEVO);
        assertThat(pedido.getLineas()).hasSize(2);
        assertThat(pedido.getLineas().getFirst().getCantidad()).isEqualTo(2);
        verify(mercadoPago, never()).crearPreferencia(any());
        verify(pedidoRepository, never()).saveAndFlush(any());
    }

    @Test
    void siMercadoPagoFallaAlCrearLaPreferenciaElErrorSube() {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.RETIRO);
        when(mercadoPago.crearPreferencia(any(Pedido.class))).thenThrow(new MercadoPagoException());

        assertThatThrownBy(() -> servicio.confirmar(NUMERO, confirmacion(null, queda(1001L, 1))))
                .isInstanceOf(MercadoPagoException.class);
    }

    @ParameterizedTest
    @EnumSource(value = EstadoDePedido.class, names = {"NUEVO", "CONFIRMADO"})
    void rechazarPasaARechazadoDesdeNuevoOConfirmado(EstadoDePedido estado) {
        Pedido pedido = enLaBase(estado, FormaDeEntrega.RETIRO);

        PedidoAdminResponse respuesta = servicio.rechazar(NUMERO);

        assertThat(respuesta.estado()).isEqualTo(EstadoDePedido.RECHAZADO);
        assertThat(respuesta.rechazadoEn()).isEqualTo(AHORA);
        assertThat(pedido.getEstado()).isEqualTo(EstadoDePedido.RECHAZADO);
    }

    @ParameterizedTest
    @EnumSource(value = EstadoDePedido.class, names = {"PAGADO", "ENTREGADO", "RECHAZADO", "VENCIDO"})
    void rechazarDesdeOtroEstadoDa409YNoCambiaNada(EstadoDePedido estado) {
        Pedido pedido = enLaBase(estado, FormaDeEntrega.RETIRO);

        assertThatThrownBy(() -> servicio.rechazar(NUMERO)).isInstanceOf(ConflictException.class);

        assertThat(pedido.getEstado()).isEqualTo(estado);
        assertThat(pedido.getRechazadoEn()).isNull();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 3599})
    void alCumplirseLas24HorasOcultaElEnlaceAunqueElPedidoSigaConfirmado(int segundosDespues) {
        Pedido pedido = confirmadoConPreferencia();
        reloj.avanzar(Duration.ofHours(23).minusSeconds(1));
        assertThat(servicio.consultarPublico(ID_PUBLICO).linkDePago()).isEqualTo(LINK);
        assertThat(servicio.detalle(NUMERO).linkDePago()).isEqualTo(LINK);

        reloj.avanzar(Duration.ofSeconds(1 + segundosDespues));

        assertThat(servicio.consultarPublico(ID_PUBLICO).linkDePago()).isNull();
        assertThat(servicio.detalle(NUMERO).linkDePago()).isNull();
        assertThat(pedido.getLinkDePago()).isEqualTo(LINK);
    }

    @Test
    void unConflictoDeVersionAlConfirmarVenceLaPreferenciaRecienCreada() {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.RETIRO);
        when(mercadoPago.crearPreferencia(any(Pedido.class))).thenReturn(new PreferenciaDePago("nueva", LINK));
        when(pedidoRepository.saveAndFlush(any(Pedido.class)))
                .thenThrow(new org.springframework.dao.OptimisticLockingFailureException("Pedido rechazado"));

        assertThatThrownBy(() -> servicio.confirmar(NUMERO, confirmacion(null, queda(1001L, 1))))
                .isInstanceOf(ConflictException.class);

        verify(mercadoPago).vencerPreferencia("nueva");
    }

    @Test
    void unConflictoConOtraConfirmacionQueGuardoLaMismaPreferenciaNoLaVence() {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.RETIRO);
        Pedido ganador = existente(EstadoDePedido.CONFIRMADO, FormaDeEntrega.RETIRO);
        ganador.setPreferenciaId("compartida");
        when(pedidoRepository.findById(NUMERO)).thenReturn(Optional.of(ganador));
        when(mercadoPago.crearPreferencia(any(Pedido.class))).thenReturn(new PreferenciaDePago("compartida", LINK));
        when(pedidoRepository.saveAndFlush(any(Pedido.class)))
                .thenThrow(new org.springframework.dao.OptimisticLockingFailureException("Otra confirmación"));

        assertThatThrownBy(() -> servicio.confirmar(NUMERO, confirmacion(null, queda(1001L, 1))))
                .isInstanceOf(ConflictException.class);

        verify(mercadoPago, never()).vencerPreferencia(any());
    }

    private Pedido confirmadoConPreferencia() {
        Pedido pedido = enLaBase(EstadoDePedido.CONFIRMADO, FormaDeEntrega.RETIRO);
        pedido.setPreferenciaId("pref-123");
        pedido.setLinkDePago(LINK);
        pedido.setConfirmadoEn(AHORA.minus(Duration.ofHours(1)));
        pedido.setVenceEn(AHORA.plus(Duration.ofHours(23)));
        return pedido;
    }

    @Test
    void rechazarUnPedidoConfirmadoVenceSuPreferenciaEnMercadoPago() {
        confirmadoConPreferencia();

        servicio.rechazar(NUMERO);

        verify(mercadoPago).vencerPreferencia("pref-123");
    }

    @Test
    void rechazarUnPedidoNuevoNoLlamaAMercadoPago() {
        enLaBase(EstadoDePedido.NUEVO, FormaDeEntrega.RETIRO);

        servicio.rechazar(NUMERO);

        verify(mercadoPago, never()).vencerPreferencia(any());
    }

    @Test
    void siMercadoPagoFallaAlVencerLaPreferenciaElRechazoSigueYQuedaEnElLog() {
        Pedido pedido = confirmadoConPreferencia();
        doThrow(new MercadoPagoException()).when(mercadoPago).vencerPreferencia("pref-123");
        Logger logger = (Logger) LoggerFactory.getLogger("com.catalogo.api");
        ListAppender<ILoggingEvent> registro = new ListAppender<>();
        registro.start();
        logger.addAppender(registro);
        try {
            PedidoAdminResponse respuesta = servicio.rechazar(NUMERO);

            assertThat(respuesta.estado()).isEqualTo(EstadoDePedido.RECHAZADO);
            assertThat(pedido.getEstado()).isEqualTo(EstadoDePedido.RECHAZADO);
            assertThat(registro.list).anySatisfy(evento -> {
                assertThat(evento.getLevel().isGreaterOrEqual(Level.WARN)).isTrue();
                assertThat(evento.getFormattedMessage()).containsAnyOf(String.valueOf(NUMERO), "pref-123");
            });
        } finally {
            logger.detachAppender(registro);
        }
    }

    @Test
    void elPedidoRechazadoConservaElLinkDePagoYElIdDeLaPreferencia() {
        Pedido pedido = confirmadoConPreferencia();

        servicio.rechazar(NUMERO);

        assertThat(pedido.getPreferenciaId()).isEqualTo("pref-123");
        assertThat(pedido.getLinkDePago()).isEqualTo(LINK);
    }

    @Test
    void rechazarUnNumeroInexistenteDa404() {
        assertThatThrownBy(() -> servicio.rechazar(999L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void entregarPasaUnPagadoAEntregado() {
        Pedido pedido = enLaBase(EstadoDePedido.PAGADO, FormaDeEntrega.RETIRO);

        PedidoAdminResponse respuesta = servicio.entregar(NUMERO);

        assertThat(respuesta.estado()).isEqualTo(EstadoDePedido.ENTREGADO);
        assertThat(respuesta.entregadoEn()).isEqualTo(AHORA);
        assertThat(pedido.getEstado()).isEqualTo(EstadoDePedido.ENTREGADO);
    }

    @ParameterizedTest
    @EnumSource(value = EstadoDePedido.class, names = "PAGADO", mode = EnumSource.Mode.EXCLUDE)
    void soloSePuedeEntregarUnPedidoPagado(EstadoDePedido estado) {
        Pedido pedido = enLaBase(estado, FormaDeEntrega.RETIRO);

        assertThatThrownBy(() -> servicio.entregar(NUMERO)).isInstanceOf(ConflictException.class);

        assertThat(pedido.getEstado()).isEqualTo(estado);
        assertThat(pedido.getEntregadoEn()).isNull();
    }

    @Test
    void entregarUnNumeroInexistenteDa404() {
        assertThatThrownBy(() -> servicio.entregar(999L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void vencerPasaAVencidoLosConfirmadosQueVencieronHastaAhoraYDiceCuantos() {
        Pedido viejo = existente(EstadoDePedido.CONFIRMADO, FormaDeEntrega.RETIRO);
        viejo.setVenceEn(AHORA.minusSeconds(1));
        Pedido justo = existente(EstadoDePedido.CONFIRMADO, FormaDeEntrega.RETIRO);
        justo.setNumero(124L);
        justo.setVenceEn(AHORA);
        when(pedidoRepository.findByEstadoAndVenceEnLessThanEqual(EstadoDePedido.CONFIRMADO, AHORA))
                .thenReturn(List.of(viejo, justo));

        int vencidos = servicio.vencerConfirmadosViejos();

        assertThat(vencidos).isEqualTo(2);
        assertThat(viejo.getEstado()).isEqualTo(EstadoDePedido.VENCIDO);
        assertThat(justo.getEstado()).isEqualTo(EstadoDePedido.VENCIDO);
    }

    @Test
    void sinConfirmadosVencidosNoVenceNinguno() {
        when(pedidoRepository.findByEstadoAndVenceEnLessThanEqual(EstadoDePedido.CONFIRMADO, AHORA))
                .thenReturn(List.of());

        assertThat(servicio.vencerConfirmadosViejos()).isZero();
    }
}
