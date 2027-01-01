package com.catalogo.api.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.domain.ArticuloDeProveedor;
import com.catalogo.api.domain.BusinessConfig;
import com.catalogo.api.domain.Category;
import com.catalogo.api.domain.ImportacionDeLista;
import com.catalogo.api.domain.Product;
import com.catalogo.api.repository.ProveedorRepository;
import com.catalogo.api.domain.ProductVariant;
import com.catalogo.api.enumeration.EstadoDeImportacion;
import com.catalogo.api.fixture.FixtureDeMysql;
import com.catalogo.api.fixture.ListaDelProveedorDePrueba;
import com.catalogo.api.fixture.ListaDelProveedorDePrueba.Formato;
import com.catalogo.api.repository.ArticuloDeProveedorRepository;
import com.catalogo.api.repository.BusinessConfigRepository;
import com.catalogo.api.repository.CategoryRepository;
import com.catalogo.api.repository.ImportacionDeListaRepository;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
import com.catalogo.api.service.foto.FotosDeProveedorService;
import com.catalogo.api.service.listaDelProveedor.ImportacionDeListaService;
import com.catalogo.api.util.ListaDelProveedorUtil;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Import(FixtureDeMysql.class)
@SpringBootTest(properties = {
        "app.jwt.secret=integration-test-secret-key-at-least-32-bytes-long",
        "app.jwt.expiration-hours=8",
        "app.admin.username=admin",
        "app.admin.password-hash=$2a$10$1lBUFJewmbH3jPlhO7yFEuCRUTSGxf26k7CByJ4HqBvVA2GVdb/xu"
})
@AutoConfigureMockMvc
class ListaDelProveedorIntegrationTest {

    @Autowired
    private ProveedorRepository proveedores;

    private static final String RUTA = "/api/admin/lista-del-proveedor";
    private static final String ERROR_GENERICO = "No se pudo procesar la lista. Probá de nuevo.";
    private static final Duration ESPERA_MAXIMA = Duration.ofSeconds(20);
    private static final String FOTO_A_MANO = "https://res.cloudinary.com/romy/image/upload/a-mano.jpg";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VerificacionHumanaService verificacionHumana;

    @MockitoBean
    private FotosDeProveedorService fotosDeProveedor;

    @Autowired
    private CategoryRepository categoryRepository;

    @MockitoSpyBean
    private ProductRepository productRepository;

    @MockitoSpyBean(name = "ejecutorDeListas")
    private ExecutorService ejecutor;

    @Autowired
    private DataSource datos;

    @Autowired
    private ArticuloDeProveedorRepository articuloDeProveedorRepository;

    @Autowired
    private BusinessConfigRepository businessConfigRepository;

    @Autowired
    private ImportacionDeListaRepository importacionDeListaRepository;

    @Autowired
    private ImportacionDeListaService importacionDeListaService;

    @Autowired
    private ObjectMapper objectMapper;

    private Category categoria;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        importacionDeListaRepository.deleteAll();
        productRepository.deleteAll();
        articuloDeProveedorRepository.deleteAll();
        margen("40");
        categoria = categoryRepository.save(Category.builder()
                .name("Lista del proveedor " + System.nanoTime())
                .displayOrder(0)
                .active(true)
                .build());
        when(fotosDeProveedor.encolar(any(), any())).thenAnswer(invocation -> ((Collection<?>) invocation.getArgument(1)).size());
        token = obtenerToken();
    }

    @Test
    void descartaSoloLaFilaCuyoPrecioConMargenDesbordaAlRedondear() throws Exception {
        margen("100");
        Product valido = guardar("Válido", "33754", "100.00", null);
        Product invalido = guardar("Inválido", "33755", "200.00", null);
        var lista = ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "VALIDO", "7790000000011", "$ 49.999.999,74");
        int fila = lista.proximaFilaComoLaMuestraExcel();
        lista.articulo("33755", "INVALIDO", "7790000000028", "$ 49.999.999,75");

        JsonNode carga = subir(lista);

        assertThat(carga.get("estado").asString()).isEqualTo("TERMINADA");
        assertThat(carga.at("/resultado/filasInvalidas").size()).isOne();
        assertThat(carga.at("/resultado/filasInvalidas/0").asInt()).isEqualTo(fila);
        assertThat(precioDe(valido)).isEqualByComparingTo("99999999.00");
        assertThat(precioDe(invalido)).isEqualByComparingTo("200.00");
        assertThat(articuloDeProveedorRepository.findByProveedorIdAndCodigo(1L, "33755").isPresent()).isFalse();
    }

    @Test
    void alActualizarPreciosOtraConexionNoPuedeBloquearLaImportacionEnProceso() throws Exception {
        Product producto = guardar("Lápiz", "33754", "100.00", null);
        AtomicInteger errorDeMysql = new AtomicInteger();
        doAnswer(llamada -> {
            try (var conexion = datos.getConnection(); var consulta = conexion.createStatement()) {
                conexion.setAutoCommit(false);
                try {
                    consulta.executeQuery("SELECT id FROM importacion_de_lista WHERE estado = 'EN_PROCESO' FOR UPDATE NOWAIT");
                } catch (SQLException error) {
                    errorDeMysql.set(error.getErrorCode());
                } finally {
                    conexion.rollback();
                }
            }
            return org.mockito.Mockito.mockingDetails(productRepository).getMockCreationSettings()
                    .getDefaultAnswer().answer(llamada);
        }).when(productRepository).findByProveedorIdAndCodeIsNotNull(1L);

        JsonNode carga = subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "LAPIZ", "7790000000011", "$ 200,00"));

        assertThat(carga.get("estado").asString()).isEqualTo("TERMINADA");
        assertThat(precioDe(producto)).isEqualByComparingTo("280.00");
        assertThat(errorDeMysql.get()).as("MySQL debe rechazar FOR UPDATE NOWAIT por el bloqueo").isEqualTo(3572);
    }

    @Test
    @SuppressWarnings("try")
    void vencerInterrumpeLaLecturaYLaSegundaCargaTerminaAntesDeLiberarLaPrimera() throws Exception {
        Product producto = guardar("Lápiz", "33754", "100.00", null);
        Product soloEnLaVencida = guardar("Goma", "33755", "50.00", null);
        CountDownLatch leyendo = new CountDownLatch(1);
        CountDownLatch liberar = new CountDownLatch(1);
        CountDownLatch salio = new CountDownLatch(1);
        AtomicBoolean interrumpida = new AtomicBoolean();
        AtomicBoolean primeraTarea = new AtomicBoolean(true);
        doAnswer(llamada -> {
            if (!primeraTarea.getAndSet(false)) {
                return llamada.callRealMethod();
            }
            Runnable tarea = llamada.getArgument(0);
            ejecutor.execute(() -> {
                try (var lector = mockStatic(ListaDelProveedorUtil.class, lectura -> {
                        Object resultado = lectura.callRealMethod();
                        if (!lectura.getMethod().getName().equals("leer")) {
                            return resultado;
                        }
                        leyendo.countDown();
                        while (liberar.getCount() > 0) {
                            try {
                                if (!liberar.await(45, TimeUnit.SECONDS)) {
                                    throw new IllegalStateException("La prueba no liberó la lectura");
                                }
                            } catch (InterruptedException e) {
                                interrumpida.set(true);
                            }
                        }
                        return resultado;
                    })) {
                    tarea.run();
                } finally {
                    salio.countDown();
                }
            });
            return null;
        }).when(ejecutor).execute(any(Runnable.class));

        var primera = importacionDeListaService.iniciar(1L, ListaDelProveedorDePrueba.delProveedor()
                .articulo("33755", "GOMA", "7790000000028", "$ 900,00")
                .articulo("33754", "ANTERIOR", "7790000000011", "$ 300,00").bytes());
        boolean segundaTermino;
        long segunda;
        try {
            assertThat(leyendo.await(20, TimeUnit.SECONDS)).isTrue();
            var colgada = importacionDeListaRepository.findById(primera.id()).orElseThrow();
            colgada.setIniciadaEn(Instant.now().minus(Duration.ofMinutes(11)));
            importacionDeListaRepository.saveAndFlush(colgada);
            assertThat(importacionDeListaService.ultima(1L).orElseThrow().estado()).isEqualTo(EstadoDeImportacion.FALLIDA);
            segunda = importacionDeListaService.iniciar(1L, ListaDelProveedorDePrueba.delProveedor()
                    .articulo("33754", "NUEVA", "7790000000011", "$ 200,00").bytes()).id();
            long limite = System.nanoTime() + Duration.ofSeconds(5).toNanos();
            while (System.nanoTime() < limite && importacionDeListaService.ultima(1L).orElseThrow().estado()
                    == EstadoDeImportacion.EN_PROCESO) {
                Thread.sleep(50);
            }
            segundaTermino = importacionDeListaService.ultima(1L).orElseThrow().estado() == EstadoDeImportacion.TERMINADA;
        } finally {
            liberar.countDown();
            assertThat(salio.await(20, TimeUnit.SECONDS)).isTrue();
        }
        esperarQueTermine(segunda);
        org.junit.jupiter.api.Assertions.assertAll(
                () -> assertThat(interrumpida.get()).as("interrupción de la primera tarea").isTrue(),
                () -> assertThat(segundaTermino).as("segunda carga con la primera aún colgada").isTrue(),
                () -> assertThat(precioDe(soloEnLaVencida)).isEqualByComparingTo("50.00"),
                () -> assertThat(precioDe(producto)).isEqualByComparingTo("280.00"),
                () -> assertThat(articuloDeProveedorRepository.findByProveedorIdAndCodigo(1L, "33754").orElseThrow().getDescripcion())
                        .isEqualTo("NUEVA"));
    }

    @Test
    void subirActualizaElPrecioPublicoDeLosProductosDeLaListaYDejaElResumenEnLaImportacion() throws Exception {
        Product boligrafo = guardar("Bolígrafo", "33754", "1000.00", null);
        Product lapiz = guardar("Lápiz", "33755", "14000.00", FOTO_A_MANO);
        Product ajeno = guardar("Ajeno", "88888", "500.00", null);

        JsonNode importacion = subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "**BOLIGRAFO PARKER", "3501179316109", "$ 25.155,90")
                .articulo(33755, "LAPIZ", "3501179316110", 10000.00)
                .articulo("50000", "GOMA", "3501179316111", "$ 300,00")
                .articulo("123456789012345678901", "CODIGO LARGO", "3501179316112", "$ 300,00"));

        assertThat(importacion.get("estado").asString()).isEqualTo("TERMINADA");
        assertThat(importacion.path("terminadaEn").isMissingNode() || importacion.path("terminadaEn").isNull()).isFalse();
        assertThat(importacion.path("error").isMissingNode() || importacion.path("error").isNull()).isTrue();
        JsonNode resultado = importacion.get("resultado");
        assertThat(resultado.get("articulosEnLista").asInt()).isEqualTo(3);
        assertThat(resultado.get("preciosActualizados").asInt()).isEqualTo(1);
        assertThat(resultado.get("preciosSinCambios").asInt()).isEqualTo(1);
        assertThat(resultado.get("productosFueraDeLaLista").asInt()).isEqualTo(1);
        assertThat(resultado.get("filasInvalidas").size()).isEqualTo(1);
        assertThat(resultado.get("filasInvalidas").get(0).asInt()).isEqualTo(11);
        assertThat(resultado.has("fotosEnCola")).isFalse();

        assertThat(precioDe(boligrafo)).isEqualByComparingTo("35218.00");
        assertThat(precioDe(lapiz)).isEqualByComparingTo("14000.00");
        assertThat(precioDe(ajeno)).isEqualByComparingTo("500.00");
    }

    @Test
    void subirResponde202ConLaImportacionYLaGuarda() throws Exception {
        MvcResult respuesta = enviar(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "BOLIGRAFO", "1", "$ 1.000,00").bytes())
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.iniciadaEn").isNotEmpty())
                .andReturn();
        long id = objectMapper.readTree(respuesta.getResponse().getContentAsString()).get("id").asLong();

        assertThat(esperarQueTermine(id).get("estado").asString()).isEqualTo("TERMINADA");
        assertThat(importacionDeListaRepository.findById(id)).isPresent();
    }

    @Test
    void subirNoTocaLasVariantesNiLosProductosSinCodigo() throws Exception {
        Product boligrafo = guardar("Bolígrafo", "33754", "1000.00", null);
        Product sinCodigo = guardar("Sin código", null, "100.00", null);

        assertThat(subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "BOLIGRAFO", "3501179316109", "$ 1.000,00"))
                .get("estado").asString()).isEqualTo("TERMINADA");

        Product recargado = productRepository.findByIdWithVariants(boligrafo.getId()).orElseThrow();
        assertThat(recargado.getPrice()).isEqualByComparingTo("1400.00");
        assertThat(recargado.getVariants()).hasSize(1);
        assertThat(recargado.getVariants().getFirst().getPrice()).isEqualByComparingTo("800.00");
        assertThat(precioDe(sinCodigo)).isEqualByComparingTo("100.00");
    }

    @ParameterizedTest
    @EnumSource(Formato.class)
    void subirGuardaCadaArticuloDeLaListaConSusDatos(Formato formato) throws Exception {
        assertThat(subir(ListaDelProveedorDePrueba.delProveedor(formato)
                .articulo(33754, "**BOLIGRAFO PARKER URBAN PERLA RB F.BLK GB", 3501179316109L, "$ 25.155,90"))
                .get("estado").asString()).isEqualTo("TERMINADA");

        ArticuloDeProveedor articulo = articuloDeProveedorRepository.findByProveedorIdAndCodigo(1L, "33754").orElseThrow();
        assertThat(articulo.getDescripcion()).isEqualTo("BOLIGRAFO PARKER URBAN PERLA RB F.BLK GB");
        assertThat(articulo.getEan()).isEqualTo("3501179316109");
        assertThat(articulo.getPrecioConIva()).isEqualByComparingTo("25155.90");
    }

    @Test
    void subirReemplazaLaListaGuardadaPorLaNueva() throws Exception {
        subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("10001", "VIEJO", "1", "$ 100,00")
                .articulo("10002", "SIGUE", "2", "$ 200,00"));

        subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("10002", "SIGUE CON OTRO PRECIO", "2", "$ 250,00")
                .articulo("10003", "NUEVO", "3", "$ 300,00"));

        assertThat(articuloDeProveedorRepository.findAll())
                .extracting(ArticuloDeProveedor::getCodigo)
                .containsExactlyInAnyOrder("10002", "10003");
        ArticuloDeProveedor sigue = articuloDeProveedorRepository.findByProveedorIdAndCodigo(1L, "10002").orElseThrow();
        assertThat(sigue.getDescripcion()).isEqualTo("SIGUE CON OTRO PRECIO");
        assertThat(sigue.getPrecioConIva()).isEqualByComparingTo("250.00");
    }

    @Test
    void subirLaListaNoEncolaFotosAunqueHayaProductosDeLaListaSinFoto() throws Exception {
        guardar("Lápiz sin foto", "33755", "14000.00", null);
        guardar("Bolígrafo con foto", "33754", "1000.00", FOTO_A_MANO);
        guardar("Ajeno sin foto", "88888", "500.00", null);

        JsonNode importacion = subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "BOLIGRAFO", "1", "$ 25.155,90")
                .articulo("33755", "LAPIZ", "2", "$ 10.000,00")
                .articulo("50000", "GOMA", "3", "$ 300,00"));

        assertThat(importacion.get("estado").asString()).isEqualTo("TERMINADA");
        assertThat(importacion.get("resultado").has("fotosEnCola")).isFalse();
        assertThat(codigosEncolados()).isEmpty();
    }

    @Test
    void unaListaSinFilaDeTitulosQuedaFallidaConSuMensajeYNoCambiaNada() throws Exception {
        Product boligrafo = guardar("Bolígrafo", "33754", "1000.00", null);
        subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "BOLIGRAFO", "1", "$ 25.155,90"));

        JsonNode importacion = subir(ListaDelProveedorDePrueba.vacia(Formato.XLSX)
                .fila("Código", "Descripcion", "Precio")
                .fila("33754", "BOLIGRAFO OTRO", "$ 99.999,00")
                .fila("40000", "NUEVO", "$ 10,00"));

        assertThat(importacion.get("estado").asString()).isEqualTo("FALLIDA");
        assertThat(importacion.get("error").asString()).isNotBlank().isNotEqualTo(ERROR_GENERICO);
        assertThat(importacion.path("resultado").isMissingNode() || importacion.path("resultado").isNull()).isTrue();
        assertThat(articuloDeProveedorRepository.findAll())
                .extracting(ArticuloDeProveedor::getCodigo)
                .containsExactly("33754");
        assertThat(articuloDeProveedorRepository.findByProveedorIdAndCodigo(1L, "33754").orElseThrow().getPrecioConIva())
                .isEqualByComparingTo("25155.90");
        assertThat(precioDe(boligrafo)).isEqualByComparingTo("35218.00");
    }

    @Test
    void unaListaSinNingunaFilaValidaQuedaFallidaYNoCambiaNada() throws Exception {
        Product boligrafo = guardar("Bolígrafo", "33754", "1000.00", null);
        subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "BOLIGRAFO", "1", "$ 25.155,90"));
        clearInvocations(fotosDeProveedor);

        JsonNode importacion = subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("123456789012345678901", "CODIGO LARGO", "1", "$ 100,00")
                .articulo("33754", "SIN PRECIO", "2", "consultar"));

        assertThat(importacion.get("estado").asString()).isEqualTo("FALLIDA");
        assertThat(importacion.get("error").asString()).isNotBlank().isNotEqualTo(ERROR_GENERICO);
        assertThat(articuloDeProveedorRepository.findAll())
                .extracting(ArticuloDeProveedor::getCodigo)
                .containsExactly("33754");
        assertThat(precioDe(boligrafo)).isEqualByComparingTo("35218.00");
        assertThat(codigosEncolados()).isEmpty();
    }

    @Test
    void unArchivoQueNoEsUnExcelQuedaFallidoConElMensajeQueLoExplica() throws Exception {
        MvcResult respuesta = mockMvc.perform(multipart(RUTA)
                .param("proveedorId", "1")
                        .file(new MockMultipartFile("archivo", "lista.csv", "text/csv",
                                "Código,Precio c/ IVA\n33754,100\n".getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isAccepted())
                .andReturn();
        long id = objectMapper.readTree(respuesta.getResponse().getContentAsString()).get("id").asLong();

        JsonNode importacion = esperarQueTermine(id);
        assertThat(importacion.get("estado").asString()).isEqualTo("FALLIDA");
        assertThat(importacion.get("error").asString()).isNotBlank().isNotEqualTo(ERROR_GENERICO);
    }

    @Test
    void subirMientrasOtraListaSeProcesaDevuelve409SinGuardarNada() throws Exception {
        enProceso(Instant.now());
        long antes = importacionDeListaRepository.count();

        enviar(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "BOLIGRAFO", "1", "$ 1.000,00").bytes())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Ya se está procesando una lista. Esperá a que termine."));

        assertThat(importacionDeListaRepository.count()).isEqualTo(antes);
        assertThat(articuloDeProveedorRepository.count()).isZero();
    }

    @Test
    void sinNingunaImportacionLaUltimaDevuelve204() throws Exception {
        MvcResult resultado = mockMvc.perform(get(RUTA + "/importaciones/ultima").param("proveedorId", "1")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent())
                .andReturn();

        assertThat(resultado.getResponse().getContentAsString()).isEmpty();
    }

    @Test
    void laUltimaImportacionEsLaMasReciente() throws Exception {
        long primera = subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("10001", "UNO", "1", "$ 100,00")).get("id").asLong();
        long segunda = subir(ListaDelProveedorDePrueba.vacia(Formato.XLSX)
                .fila("nada que ver")).get("id").asLong();

        JsonNode ultima = ultima();
        assertThat(segunda).isNotEqualTo(primera);
        assertThat(ultima.get("id").asLong()).isEqualTo(segunda);
        assertThat(ultima.get("estado").asString()).isEqualTo("FALLIDA");
    }

    @Test
    void alArrancarUnaImportacionQueQuedoEnProcesoPasaAFallidaYLasDemasNoCambian() throws Exception {
        ImportacionDeLista terminada = new ImportacionDeLista();
        terminada.setProveedor(proveedores.findById(1L).orElseThrow());
        terminada.setEstado(EstadoDeImportacion.TERMINADA);
        terminada.setIniciadaEn(Instant.parse("2026-11-30T10:00:00Z"));
        terminada.setTerminadaEn(Instant.parse("2026-11-30T10:01:00Z"));
        terminada.setArticulosEnLista(3);
        terminada.setPreciosActualizados(1);
        terminada.setPreciosSinCambios(1);
        terminada.setProductosFueraDeLaLista(0);
        terminada.setFilasInvalidas("11");
        terminada = importacionDeListaRepository.save(terminada);
        ImportacionDeLista interrumpida = enProceso(Instant.parse("2026-12-01T12:00:00Z"));

        importacionDeListaService.marcarInterrumpidas();

        ImportacionDeLista despues = importacionDeListaRepository.findById(interrumpida.getId()).orElseThrow();
        assertThat(despues.getEstado()).isEqualTo(EstadoDeImportacion.FALLIDA);
        assertThat(despues.getError()).isEqualTo("La API se reinició mientras se procesaba la lista. Subila de nuevo.");
        ImportacionDeLista intacta = importacionDeListaRepository.findById(terminada.getId()).orElseThrow();
        assertThat(intacta.getEstado()).isEqualTo(EstadoDeImportacion.TERMINADA);
        assertThat(intacta.getError()).isNull();
        assertThat(importacionDeListaRepository.existsByEstado(EstadoDeImportacion.EN_PROCESO)).isFalse();

        JsonNode ultima = ultima();
        assertThat(ultima.get("estado").asString()).isEqualTo("FALLIDA");
        assertThat(ultima.get("error").asString())
                .isEqualTo("La API se reinició mientras se procesaba la lista. Subila de nuevo.");
    }

    @Test
    void despuesDeMarcarLaInterrumpidaSePuedeSubirOtraLista() throws Exception {
        enProceso(Instant.parse("2026-12-01T12:00:00Z"));
        importacionDeListaService.marcarInterrumpidas();

        assertThat(subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("10001", "UNO", "1", "$ 100,00")).get("estado").asString()).isEqualTo("TERMINADA");
    }

    @Test
    void sinBusquedaDevuelveLaListaEnteraOrdenadaPorDescripcion() throws Exception {
        subirListaParaBuscar();

        JsonNode pagina = buscar("", 0, 50);

        assertThat(pagina.get("total").asLong()).isEqualTo(5);
        assertThat(descripciones(pagina)).containsExactly(
                "ADHESIVO VINILICO", "BOLIGRAFO BIC AZUL", "BOLIGRAFO BIC ROJO", "CUADERNO ÉXITO AZUL", "LAPIZ NEGRO");
    }

    @Test
    void buscaPorTodasLasPalabrasDeLaDescripcionEnCualquierOrden() throws Exception {
        subirListaParaBuscar();

        assertThat(codigos(buscar("boligrafo azul", 0, 50))).containsExactly("10001");
        assertThat(codigos(buscar("azul boligrafo", 0, 50))).containsExactly("10001");
        assertThat(codigos(buscar("  boligrafo   azul ", 0, 50))).containsExactly("10001");
    }

    @Test
    void laBusquedaPorPalabrasOrdenaPorDescripcionYCuentaElTotal() throws Exception {
        subirListaParaBuscar();

        JsonNode pagina = buscar("azul", 0, 50);

        assertThat(codigos(pagina)).containsExactly("10001", "10003");
        assertThat(pagina.get("total").asLong()).isEqualTo(2);
    }

    @Test
    void laBusquedaNoDistingueTildesNiMayusculas() throws Exception {
        subirListaParaBuscar();

        assertThat(codigos(buscar("BOLÍGRAFO", 0, 50))).containsExactly("10001", "10002");
        assertThat(codigos(buscar("exito", 0, 50))).containsExactly("10003");
        assertThat(codigos(buscar("lápiz", 0, 50))).containsExactly("10005");
    }

    @Test
    void buscaPorCodigoExacto() throws Exception {
        subirListaParaBuscar();

        assertThat(codigos(buscar("10003", 0, 50))).containsExactly("10003");
        assertThat(buscar("1000", 0, 50).get("total").asLong()).isZero();
    }

    @Test
    void buscaPorCodigoDeBarrasExacto() throws Exception {
        subirListaParaBuscar();

        assertThat(codigos(buscar("7790000000035", 0, 50))).containsExactly("10003");
        assertThat(buscar("779000000003", 0, 50).get("total").asLong()).isZero();
    }

    @Test
    void devuelveLaPaginaPedidaYElTotalDeLaBusqueda() throws Exception {
        subirListaParaBuscar();

        JsonNode pagina = buscar("", 1, 2);

        assertThat(descripciones(pagina)).containsExactly("BOLIGRAFO BIC ROJO", "CUADERNO ÉXITO AZUL");
        assertThat(pagina.get("total").asLong()).isEqualTo(5);
    }

    @Test
    void cadaArticuloTraeSuPrecioPublicoYSiYaEstaCargado() throws Exception {
        guardar("Bolígrafo rojo", "10002", "1000.00", FOTO_A_MANO);
        subirListaParaBuscar();

        JsonNode pagina = buscar("boligrafo", 0, 50);

        JsonNode azul = pagina.get("articulos").get(0);
        assertThat(azul.get("codigo").asString()).isEqualTo("10001");
        assertThat(azul.get("descripcion").asString()).isEqualTo("BOLIGRAFO BIC AZUL");
        assertThat(azul.get("ean").asString()).isEqualTo("7790000000011");
        assertThat(azul.get("precioConIva").decimalValue()).isEqualByComparingTo("1000.00");
        assertThat(azul.get("precioPublico").decimalValue()).isEqualByComparingTo("1400.00");
        assertThat(azul.get("yaCargado").asBoolean()).isFalse();
        JsonNode rojo = pagina.get("articulos").get(1);
        assertThat(rojo.get("codigo").asString()).isEqualTo("10002");
        assertThat(rojo.get("yaCargado").asBoolean()).isTrue();
    }

    @Test
    void cargarCreaUnProductoPorCadaCodigoDeLaListaQueNoEstabaCargado() throws Exception {
        Product yaEstaba = guardar("Bolígrafo rojo de antes", "10002", "999.00", FOTO_A_MANO);
        subirListaParaBuscar();
        clearInvocations(fotosDeProveedor);
        long antes = productRepository.count();

        cargar(List.of("10001", "10002", "10003", "99999"), categoria.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.creados").value(2))
                .andExpect(jsonPath("$.yaCargados.length()").value(1))
                .andExpect(jsonPath("$.yaCargados[0]").value("10002"))
                .andExpect(jsonPath("$.noEstanEnLaLista.length()").value(1))
                .andExpect(jsonPath("$.noEstanEnLaLista[0]").value("99999"))
                .andExpect(jsonPath("$.fotosEnCola").value(2));

        assertThat(productRepository.count()).isEqualTo(antes + 2);
        Product creado = productRepository.findByIdWithVariants(
                productRepository.findByProveedorIdAndCodeIgnoreCase(1L, "10001").orElseThrow().getId()).orElseThrow();
        assertThat(creado.getCode()).isEqualTo("10001");
        assertThat(creado.getName()).isEqualTo("Bolígrafo BIC Azul");
        assertThat(creado.getPrice()).isEqualByComparingTo("1400.00");
        assertThat(creado.getCategory().getId()).isEqualTo(categoria.getId());
        assertThat(creado.isActive()).isTrue();
        assertThat(creado.getDescription()).isNull();
        assertThat(creado.getVariants()).isEmpty();
        assertThat(productRepository.findByProveedorIdAndCodeIgnoreCase(1L, "10003").orElseThrow().getName())
                .isEqualTo("Cuaderno Éxito Azul");

        Product noTocado = productRepository.findById(yaEstaba.getId()).orElseThrow();
        assertThat(noTocado.getName()).isEqualTo("Bolígrafo rojo de antes");
        assertThat(noTocado.getPrice()).isEqualByComparingTo("1400.00");
        assertThat(codigosEncolados()).containsExactlyInAnyOrder("10001", "10003");
    }

    @Test
    void losProductosCargadosAparecenComoYaCargadosEnLaLista() throws Exception {
        subirListaParaBuscar();

        cargar(List.of("10004"), categoria.getId()).andExpect(status().isOk());

        JsonNode pagina = buscar("10004", 0, 50);
        assertThat(pagina.get("articulos").get(0).get("yaCargado").asBoolean()).isTrue();
    }

    @Test
    void losProductosQueCreaLaCargaDeLaListaNacenConStock() throws Exception {
        subirListaParaBuscar();

        cargar(List.of("10001", "10003"), categoria.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.creados").value(2));

        assertThat(productRepository.findByProveedorIdAndCodeIgnoreCase(1L, "10001").orElseThrow().isSinStock()).isFalse();
        assertThat(productRepository.findByProveedorIdAndCodeIgnoreCase(1L, "10003").orElseThrow().isSinStock()).isFalse();
    }

    @Test
    void cargarConUnaCategoriaInexistenteDevuelve400SinCrearNada() throws Exception {
        subirListaParaBuscar();
        clearInvocations(fotosDeProveedor);
        long antes = productRepository.count();

        cargar(List.of("10001", "10003"), 999_999L)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        assertThat(productRepository.count()).isEqualTo(antes);
        assertThat(codigosEncolados()).isEmpty();
    }

    @Test
    void alCambiarElMargenSeRecalculaElPrecioDeLosProductosDeLaListaGuardada() throws Exception {
        Product boligrafo = guardar("Bolígrafo", "10001", "1.00", null);
        Product ajeno = guardar("Ajeno", "88888", "500.00", null);
        subirListaParaBuscar();
        assertThat(precioDe(boligrafo)).isEqualByComparingTo("1400.00");

        mockMvc.perform(put("/api/admin/business-config/margen")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoDeMargen("50")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.margenPorcentaje").value(50));

        assertThat(precioDe(boligrafo)).isEqualByComparingTo("1500.00");
        assertThat(precioDe(ajeno)).isEqualByComparingTo("500.00");
        JsonNode azul = buscar("10001", 0, 50).get("articulos").get(0);
        assertThat(azul.get("precioPublico").decimalValue()).isEqualByComparingTo("1500.00");
    }

    @Test
    void elPanelLeeElMargenYLaConfiguracionPublicaNoLoMuestra() throws Exception {
        margen("27.50");

        mockMvc.perform(get("/api/admin/business-config").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.margenPorcentaje").value(27.50));

        MvcResult publica = mockMvc.perform(get("/api/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.margenPorcentaje").doesNotExist())
                .andReturn();
        assertThat(publica.getResponse().getContentAsString()).doesNotContainIgnoringCase("margen");
    }

    @Test
    void subirUnaListaDejaLaFechaDeActualizacionDePreciosEnLaConfiguracionPublica() throws Exception {
        fechaDePrecios(null);
        Instant antes = Instant.now().minusSeconds(1);

        subirListaParaBuscar();

        JsonNode publica = configuracionPublica();
        assertThat(publica.path("preciosActualizadosEn").isNull()).isFalse();
        Instant fecha = Instant.parse(publica.get("preciosActualizadosEn").asString());
        assertThat(fecha).isAfter(antes).isBefore(Instant.now().plusSeconds(1));
    }

    @Test
    void cambiarElMargenTambienActualizaLaFechaDePrecios() throws Exception {
        fechaDePrecios(Instant.parse("2026-01-01T00:00:00Z"));
        Instant antes = Instant.now().minusSeconds(1);

        mockMvc.perform(put("/api/admin/business-config/margen")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoDeMargen("55")))
                .andExpect(status().isOk());

        assertThat(Instant.parse(configuracionPublica().get("preciosActualizadosEn").asString())).isAfter(antes);
    }

    @Test
    void guardarElMismoMargenNoTocaLaFechaDePrecios() throws Exception {
        Instant vieja = Instant.parse("2026-01-01T00:00:00Z");
        fechaDePrecios(vieja);

        mockMvc.perform(put("/api/admin/business-config/margen")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoDeMargen("40")))
                .andExpect(status().isOk());

        assertThat(Instant.parse(configuracionPublica().get("preciosActualizadosEn").asString())).isEqualTo(vieja);
    }

    @Test
    void unaListaQueNoSePudoLeerNoTocaLaFechaDePrecios() throws Exception {
        Instant vieja = Instant.parse("2026-01-01T00:00:00Z");
        fechaDePrecios(vieja);

        enviar("esto no es un excel".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        esperarQueTermine(ultima().get("id").asLong());

        assertThat(Instant.parse(configuracionPublica().get("preciosActualizadosEn").asString())).isEqualTo(vieja);
    }

    private void fechaDePrecios(Instant fecha) {
        com.catalogo.api.domain.BusinessConfig config = businessConfigRepository.findFirstByOrderByIdAsc().orElseThrow();
        config.setPreciosActualizadosEn(fecha);
        businessConfigRepository.save(config);
    }

    private JsonNode configuracionPublica() throws Exception {
        MvcResult resultado = mockMvc.perform(get("/api/config")).andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(resultado.getResponse().getContentAsString());
    }

    private void subirListaParaBuscar() throws Exception {
        JsonNode importacion = subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("10003", "CUADERNO ÉXITO AZUL", "7790000000035", "$ 2.000,00")
                .articulo("10001", "**BOLIGRAFO BIC AZUL", "7790000000011", "$ 1.000,00")
                .articulo("10005", "LAPIZ NEGRO", "7790000000059", "$ 300,00")
                .articulo("10002", "BOLIGRAFO BIC ROJO", "7790000000028", "$ 1.000,00")
                .articulo("10004", "ADHESIVO VINILICO", "7790000000042", "$ 500,00"));
        assertThat(importacion.get("estado").asString()).isEqualTo("TERMINADA");
    }

    private ResultActions enviar(byte[] contenido) throws Exception {
        return mockMvc.perform(multipart(RUTA)
                .param("proveedorId", "1")
                .file(new MockMultipartFile("archivo", "lista.xlsx",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", contenido))
                .header("Authorization", "Bearer " + token));
    }

    private JsonNode subir(ListaDelProveedorDePrueba lista) throws Exception {
        MvcResult respuesta = enviar(lista.bytes())
                .andExpect(status().isAccepted())
                .andReturn();
        long id = objectMapper.readTree(respuesta.getResponse().getContentAsString()).get("id").asLong();
        return esperarQueTermine(id);
    }

    private JsonNode esperarQueTermine(long id) throws Exception {
        long limite = System.nanoTime() + ESPERA_MAXIMA.toNanos();
        while (true) {
            JsonNode ultima = ultima();
            if (ultima.get("id").asLong() == id && !"EN_PROCESO".equals(ultima.get("estado").asString())) {
                return ultima;
            }
            assertThat(System.nanoTime()).as("la importación %d sigue en proceso", id).isLessThan(limite);
            Thread.sleep(50);
        }
    }

    private JsonNode ultima() throws Exception {
        MvcResult resultado = mockMvc.perform(get(RUTA + "/importaciones/ultima").param("proveedorId", "1")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(resultado.getResponse().getContentAsString());
    }

    private ImportacionDeLista enProceso(Instant iniciadaEn) {
        ImportacionDeLista importacion = new ImportacionDeLista();
        importacion.setProveedor(proveedores.findById(1L).orElseThrow());
        importacion.setEstado(EstadoDeImportacion.EN_PROCESO);
        importacion.setIniciadaEn(iniciadaEn);
        return importacionDeListaRepository.save(importacion);
    }

    private JsonNode buscar(String texto, int pagina, int tamanio) throws Exception {
        MvcResult resultado = mockMvc.perform(get(RUTA).param("proveedorId", "1")
                        .header("Authorization", "Bearer " + token)
                        .param("buscar", texto)
                        .param("pagina", String.valueOf(pagina))
                        .param("tamanio", String.valueOf(tamanio)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(resultado.getResponse().getContentAsString());
    }

    private ResultActions cargar(List<String> codigos, Long categoryId) throws Exception {
        String cuerpo = objectMapper.writeValueAsString(new CuerpoDeCarga(1L, codigos, categoryId));
        return mockMvc.perform(post(RUTA + "/cargar")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    private record CuerpoDeCarga(Long proveedorId, List<String> codigos, Long categoryId) {
    }

    private static List<String> codigos(JsonNode pagina) {
        List<String> codigos = new ArrayList<>();
        pagina.get("articulos").forEach(articulo -> codigos.add(articulo.get("codigo").asString()));
        return codigos;
    }

    private static List<String> descripciones(JsonNode pagina) {
        List<String> descripciones = new ArrayList<>();
        pagina.get("articulos").forEach(articulo -> descripciones.add(articulo.get("descripcion").asString()));
        return descripciones;
    }

    @SuppressWarnings("unchecked")
    private List<String> codigosEncolados() {
        ArgumentCaptor<Collection<String>> encolados = ArgumentCaptor.forClass(Collection.class);
        verify(fotosDeProveedor, atLeast(0)).encolar(any(), encolados.capture());
        return encolados.getAllValues().stream().flatMap(Collection::stream).toList();
    }

    private void margen(String porcentaje) {
        BusinessConfig config = businessConfigRepository.findFirstByOrderByIdAsc()
                .orElseGet(() -> BusinessConfig.builder()
                        .name("Librería Romy")
                        .whatsappNumber("5493624123456")
                        .currency("ARS")
                        .build());
        config.setMargenPorcentaje(new BigDecimal(porcentaje));
        businessConfigRepository.save(config);
    }

    private static String cuerpoDeMargen(String margen) {
        return "{\"margenPorcentaje\":" + margen + "}";
    }

    private Product guardar(String nombre, String codigo, String precio, String imagen) {
        Product producto = Product.builder()
                .category(categoria)
                .proveedor(proveedores.findById(1L).orElseThrow())
                .code(codigo)
                .name(nombre)
                .imageUrl(imagen)
                .price(new BigDecimal(precio))
                .active(true)
                .displayOrder(0)
                .build();
        List<ProductVariant> variantes = new ArrayList<>();
        variantes.add(ProductVariant.builder().product(producto).name("Extra").price(new BigDecimal("800.00")).active(true).build());
        producto.setVariants(variantes);
        return productRepository.save(producto);
    }

    private BigDecimal precioDe(Product producto) {
        return productRepository.findById(producto.getId()).orElseThrow().getPrice();
    }

    private String obtenerToken() throws Exception {
        MvcResult login = mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"test-password-123","turnstileToken":"turnstile-token"}"""))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(login.getResponse().getContentAsString()).get("token").asString();
    }

    @Test
    @SuppressWarnings("try")
    void laSiguienteImportacionArrancaConLaFilaVencidaBloqueada() throws Exception {
        var archivo = ListaDelProveedorDePrueba.delProveedor().articulo("33754", "PAPEL", "1", "$ 200,00").bytes();
        var primera = new AtomicBoolean(true);
        var enLectura = new CountDownLatch(1);
        var interrumpida = new CountDownLatch(1);
        var liberar = new CountDownLatch(1);
        var salio = new CountDownLatch(1);
        doAnswer(llamada -> {
            if (!primera.getAndSet(false)) {
                return llamada.callRealMethod();
            }
            Runnable tarea = llamada.getArgument(0);
            ejecutor.execute(() -> {
                try (var lector = mockStatic(ListaDelProveedorUtil.class, lectura -> {
                    var resultado = lectura.callRealMethod();
                    if (lectura.getMethod().getName().equals("leer")) {
                        enLectura.countDown();
                        try {
                            liberar.await(20, TimeUnit.SECONDS);
                        } catch (InterruptedException e) {
                            interrumpida.countDown();
                            liberar.await(20, TimeUnit.SECONDS);
                        }
                    }
                    return resultado;
                })) {
                    tarea.run();
                } finally {
                    salio.countDown();
                }
            });
            return null;
        }).when(ejecutor).execute(any(Runnable.class));

        var anterior = importacionDeListaService.iniciar(1L, archivo);
        try (var tareas = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            try (var conexion = datos.getConnection(); var consulta = conexion.prepareStatement(
                    "SELECT id FROM importacion_de_lista WHERE id=? FOR UPDATE")) {
                assertThat(enLectura.await(5, TimeUnit.SECONDS)).isTrue();
                var colgada = importacionDeListaRepository.findById(anterior.id()).orElseThrow();
                colgada.setIniciadaEn(Instant.now().minus(Duration.ofMinutes(11)));
                importacionDeListaRepository.saveAndFlush(colgada);
                conexion.setAutoCommit(false);
                consulta.setLong(1, anterior.id());
                try (var fila = consulta.executeQuery()) {
                    assertThat(fila.next()).isTrue();
                    var siguiente = tareas.submit(() -> importacionDeListaService.iniciar(1L, archivo));
                    assertThat(interrumpida.await(3, TimeUnit.SECONDS)).as("interrupción con fila bloqueada").isTrue();
                    var nueva = siguiente.get(3, TimeUnit.SECONDS);
                    assertThat(nueva.id()).isGreaterThan(anterior.id());
                    assertThat(esperarQueTermine(nueva.id()).get("estado").asString()).isEqualTo("TERMINADA");
                } finally {
                    conexion.rollback();
                }
            } finally {
                liberar.countDown();
                assertThat(salio.await(10, TimeUnit.SECONDS)).isTrue();
            }
        }
    }
}
