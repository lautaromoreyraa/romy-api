package com.catalogo.api.service.listaDelProveedor.impl;

import com.catalogo.api.mapper.listaDelProveedor.impl.ImportacionDeListaMapperImpl;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.catalogo.api.domain.ImportacionDeLista;
import com.catalogo.api.dto.response.ImportacionDeListaResponse;
import com.catalogo.api.dto.response.SubidaDeListaResponse;
import com.catalogo.api.enumeration.EstadoDeImportacion;
import com.catalogo.api.exception.ConflictException;
import com.catalogo.api.exception.ListaDelProveedorInvalidaException;
import com.catalogo.api.fixture.RelojDePrueba;
import com.catalogo.api.repository.ImportacionDeListaRepository;
import com.catalogo.api.service.listaDelProveedor.ListaDelProveedorService;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ImportacionDeListaServiceImplTest {

    private static final String YA_HAY_UNA_EN_PROCESO = "Ya se está procesando una lista. Esperá a que termine.";
    private static final String ERROR_GENERICO = "No se pudo procesar la lista. Probá de nuevo.";
    private static final String VENCIDA = "La lista tardó demasiado en procesarse. Subila de nuevo.";
    private static final Instant INICIO = Instant.parse("2026-12-01T12:00:00Z");
    private static final byte[] ARCHIVO = {1, 2, 3, 4};

    @Mock
    private ImportacionDeListaRepository repositorio;

    @Mock
    private ListaDelProveedorService lista;

    private final Map<Long, ImportacionDeLista> guardadas = new TreeMap<>();
    private final AtomicLong secuencia = new AtomicLong();
    private final List<Runnable> pendientes = new ArrayList<>();
    private final RelojDePrueba reloj = new RelojDePrueba(INICIO);
    private ListAppender<ILoggingEvent> registro;

    @BeforeEach
    void setUp() {
        when(repositorio.save(any(ImportacionDeLista.class))).thenAnswer(invocation -> guardar(invocation.getArgument(0)));
        when(repositorio.saveAndFlush(any(ImportacionDeLista.class)))
                .thenAnswer(invocation -> guardar(invocation.getArgument(0)));
        when(repositorio.findById(any())).thenAnswer(invocation ->
                Optional.ofNullable(guardadas.get((Long) invocation.getArgument(0))).map(ImportacionDeListaServiceImplTest::copia));
        when(repositorio.findAll()).thenAnswer(invocation ->
                guardadas.values().stream().map(ImportacionDeListaServiceImplTest::copia).toList());
        when(repositorio.findFirstByProveedorIdOrderByIdDesc(1L)).thenAnswer(invocation -> guardadas.values().stream()
                .max(Comparator.comparing(ImportacionDeLista::getId))
                .map(ImportacionDeListaServiceImplTest::copia));
        when(repositorio.existsByEstado(any())).thenAnswer(invocation -> guardadas.values().stream()
                .anyMatch(importacion -> importacion.getEstado() == invocation.getArgument(0)));

        registro = new ListAppender<>();
        registro.start();
        logger().addAppender(registro);
    }

    @AfterEach
    void tearDown() {
        logger().detachAppender(registro);
    }

    private static Logger logger() {
        return (Logger) LoggerFactory.getLogger(ImportacionDeListaServiceImpl.class);
    }

    private ImportacionDeLista guardar(ImportacionDeLista importacion) {
        if (importacion.getId() == null) {
            importacion.setId(secuencia.incrementAndGet());
        }
        guardadas.put(importacion.getId(), copia(importacion));
        return importacion;
    }

    private static ImportacionDeLista copia(ImportacionDeLista original) {
        ImportacionDeLista copia = new ImportacionDeLista();
        copia.setId(original.getId());
        copia.setProveedor(original.getProveedor());
        copia.setEstado(original.getEstado());
        copia.setIniciadaEn(original.getIniciadaEn());
        copia.setTerminadaEn(original.getTerminadaEn());
        copia.setArticulosEnLista(original.getArticulosEnLista());
        copia.setPreciosActualizados(original.getPreciosActualizados());
        copia.setPreciosSinCambios(original.getPreciosSinCambios());
        copia.setProductosFueraDeLaLista(original.getProductosFueraDeLaLista());
        copia.setFilasInvalidas(original.getFilasInvalidas());
        copia.setError(original.getError());
        return copia;
    }

    @Test
    void vencerUnaImportacionInterrumpeAlHiloQueLaEstaProcesando() throws Exception {
        CountDownLatch leyendo = new CountDownLatch(1);
        CountDownLatch interrumpida = new CountDownLatch(1);
        CountDownLatch liberar = new CountDownLatch(1);
        when(lista.subir(any(), any(), any())).thenAnswer(llamada -> {
            leyendo.countDown();
            try {
                liberar.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                interrumpida.countDown();
            }
            return new SubidaDeListaResponse(1, 0, 0, 0, List.of());
        });
        try (var ejecutor = Executors.newVirtualThreadPerTaskExecutor()) {
            var servicio = servicio(ejecutor);
            var escribioAntesDeInterrumpir = new java.util.concurrent.atomic.AtomicBoolean();
            when(repositorio.save(any(ImportacionDeLista.class))).thenAnswer(llamada -> {
                ImportacionDeLista fila = llamada.getArgument(0);
                if (fila.getEstado() == EstadoDeImportacion.FALLIDA && !interrumpida.await(1, TimeUnit.SECONDS)) {
                    escribioAntesDeInterrumpir.set(true);
                }
                return guardar(fila);
            });
            try {
                servicio.iniciar(1L, ARCHIVO);
                assertThat(leyendo.await(5, TimeUnit.SECONDS)).isTrue();
                reloj.avanzar(Duration.ofMinutes(11));
                assertThat(servicio.ultima(1L).orElseThrow().estado()).isEqualTo(EstadoDeImportacion.FALLIDA);
                assertThat(interrumpida.await(2, TimeUnit.SECONDS)).as("interrupción al vencer").isTrue();
                assertThat(escribioAntesDeInterrumpir.get()).as("escritura antes de interrumpir").isFalse();
            } finally {
                liberar.countDown();
            }
        }
    }

    private void yaHabia(EstadoDeImportacion estado) {
        ImportacionDeLista importacion = new ImportacionDeLista();
        importacion.setEstado(estado);
        importacion.setIniciadaEn(INICIO.minus(Duration.ofMinutes(1)));
        guardar(importacion);
    }

    private ImportacionDeListaServiceImpl servicio(Executor ejecutor) {
        com.catalogo.api.repository.ProveedorRepository proveedores = org.mockito.Mockito.mock(com.catalogo.api.repository.ProveedorRepository.class);
        org.mockito.Mockito.when(proveedores.existsById(org.mockito.ArgumentMatchers.any())).thenReturn(true);
        return new ImportacionDeListaServiceImpl(repositorio, lista, ejecutor, reloj, new ImportacionDeListaMapperImpl(), proveedores);
    }

    private ImportacionDeListaServiceImpl servicioQueProcesaEnElActo() {
        return servicio(Runnable::run);
    }

    private ImportacionDeListaServiceImpl servicioQueDejaElProcesamientoPendiente() {
        return servicio(pendientes::add);
    }

    private void procesarLoPendiente() {
        List<Runnable> tareas = List.copyOf(pendientes);
        pendientes.clear();
        tareas.forEach(Runnable::run);
    }

    @Test
    void iniciarGuardaLaImportacionEnProcesoYLaDevuelveSinEsperarElProcesamiento() {
        ImportacionDeListaResponse respuesta = servicioQueDejaElProcesamientoPendiente().iniciar(1L, ARCHIVO);

        assertThat(respuesta.id()).isNotNull();
        assertThat(respuesta.estado()).isEqualTo(EstadoDeImportacion.EN_PROCESO);
        assertThat(respuesta.iniciadaEn()).isEqualTo(INICIO);
        assertThat(respuesta.terminadaEn()).isNull();
        assertThat(respuesta.resultado()).isNull();
        assertThat(respuesta.error()).isNull();
        assertThat(guardadas.get(respuesta.id()).getEstado()).isEqualTo(EstadoDeImportacion.EN_PROCESO);
        assertThat(pendientes).hasSize(1);
        verify(lista, never()).subir(any(), any(), any());
    }

    @Test
    void laListaSeLeeEnElEjecutorConElContenidoDelArchivoRecibido() {
        AtomicReference<byte[]> leido = new AtomicReference<>();
        when(lista.subir(any(), any(), any())).thenAnswer(invocation -> {
            leido.set(((InputStream) invocation.getArgument(1)).readAllBytes());
            return new SubidaDeListaResponse(1, 0, 0, 0, List.of());
        });
        ImportacionDeListaServiceImpl servicio = servicioQueDejaElProcesamientoPendiente();
        servicio.iniciar(1L, ARCHIVO);

        procesarLoPendiente();

        assertThat(leido.get()).isEqualTo(ARCHIVO);
    }

    @Test
    void unaListaProcesadaQuedaTerminadaConElResultadoYLaHoraDeFin() {
        when(lista.subir(any(), any(), any())).thenReturn(new SubidaDeListaResponse(1520, 37, 4, 2, List.of(11, 15)));
        ImportacionDeListaServiceImpl servicio = servicioQueDejaElProcesamientoPendiente();
        ImportacionDeListaResponse iniciada = servicio.iniciar(1L, ARCHIVO);
        reloj.avanzar(Duration.ofMinutes(3));

        procesarLoPendiente();

        ImportacionDeListaResponse ultima = servicio.ultima(1L).orElseThrow();
        assertThat(ultima.id()).isEqualTo(iniciada.id());
        assertThat(ultima.estado()).isEqualTo(EstadoDeImportacion.TERMINADA);
        assertThat(ultima.iniciadaEn()).isEqualTo(INICIO);
        assertThat(ultima.terminadaEn()).isEqualTo(INICIO.plus(Duration.ofMinutes(3)));
        assertThat(ultima.resultado()).isEqualTo(new SubidaDeListaResponse(1520, 37, 4, 2, List.of(11, 15)));
        assertThat(ultima.error()).isNull();
    }

    @Test
    void unaListaTerminadaSinFilasInvalidasDevuelveLasFilasInvalidasVacias() {
        when(lista.subir(any(), any(), any())).thenReturn(new SubidaDeListaResponse(3, 1, 1, 0, List.of()));
        ImportacionDeListaServiceImpl servicio = servicioQueProcesaEnElActo();

        servicio.iniciar(1L, ARCHIVO);

        assertThat(servicio.ultima(1L).orElseThrow().resultado())
                .isEqualTo(new SubidaDeListaResponse(3, 1, 1, 0, List.of()));
    }

    @Test
    void unaListaInvalidaQuedaFallidaConElMensajeQueLoExplicaYSinResultado() {
        when(lista.subir(any(), any(), any())).thenThrow(
                new ListaDelProveedorInvalidaException("No se encontró la fila de títulos de la lista"));
        ImportacionDeListaServiceImpl servicio = servicioQueProcesaEnElActo();

        assertThatCode(() -> servicio.iniciar(1L, ARCHIVO)).doesNotThrowAnyException();

        ImportacionDeListaResponse ultima = servicio.ultima(1L).orElseThrow();
        assertThat(ultima.estado()).isEqualTo(EstadoDeImportacion.FALLIDA);
        assertThat(ultima.error()).isEqualTo("No se encontró la fila de títulos de la lista");
        assertThat(ultima.resultado()).isNull();
    }

    @Test
    void unErrorInesperadoQuedaFallidaConUnMensajeGenericoYElDetalleVaAlLog() {
        when(lista.subir(any(), any(), any())).thenThrow(new IllegalStateException("Deadlock found when trying to get lock"));
        ImportacionDeListaServiceImpl servicio = servicioQueProcesaEnElActo();

        assertThatCode(() -> servicio.iniciar(1L, ARCHIVO)).doesNotThrowAnyException();

        ImportacionDeListaResponse ultima = servicio.ultima(1L).orElseThrow();
        assertThat(ultima.estado()).isEqualTo(EstadoDeImportacion.FALLIDA);
        assertThat(ultima.error()).isEqualTo(ERROR_GENERICO);
        assertThat(ultima.resultado()).isNull();
        assertThat(registro.list).anySatisfy(evento -> {
            assertThat(evento.getLevel()).isEqualTo(Level.ERROR);
            assertThat(evento.getThrowableProxy()).isNotNull();
            assertThat(evento.getThrowableProxy().getMessage()).isEqualTo("Deadlock found when trying to get lock");
        });
    }

    @Test
    void iniciarConOtraImportacionEnProcesoLanzaConflictoSinGuardarNiProcesarNada() {
        yaHabia(EstadoDeImportacion.EN_PROCESO);
        ImportacionDeListaServiceImpl servicio = servicioQueDejaElProcesamientoPendiente();

        assertThatThrownBy(() -> servicio.iniciar(1L, ARCHIVO))
                .isInstanceOf(ConflictException.class)
                .hasMessage(YA_HAY_UNA_EN_PROCESO);

        assertThat(guardadas).hasSize(1);
        assertThat(pendientes).isEmpty();
        verify(lista, never()).subir(any(), any(), any());
    }

    @Test
    void iniciarDespuesDeUnaTerminadaOUnaFallidaEmpiezaUnaNueva() {
        yaHabia(EstadoDeImportacion.TERMINADA);
        yaHabia(EstadoDeImportacion.FALLIDA);
        ImportacionDeListaServiceImpl servicio = servicioQueDejaElProcesamientoPendiente();

        ImportacionDeListaResponse respuesta = servicio.iniciar(1L, ARCHIVO);

        assertThat(respuesta.estado()).isEqualTo(EstadoDeImportacion.EN_PROCESO);
        assertThat(guardadas).hasSize(3);
        assertThat(servicio.ultima(1L).orElseThrow().id()).isEqualTo(respuesta.id());
    }

    @Test
    void sinNingunaImportacionLaUltimaEsVacia() {
        assertThat(servicioQueProcesaEnElActo().ultima(1L)).isEmpty();
    }

    @Test
    void laUltimaEsLaImportacionMasReciente() {
        when(lista.subir(any(), any(), any())).thenReturn(new SubidaDeListaResponse(1, 0, 0, 0, List.of()));
        ImportacionDeListaServiceImpl servicio = servicioQueProcesaEnElActo();
        servicio.iniciar(1L, ARCHIVO);
        ImportacionDeListaResponse segunda = servicio.iniciar(1L, ARCHIVO);

        assertThat(servicio.ultima(1L).orElseThrow().id()).isEqualTo(segunda.id());
    }

    @Test
    void laUltimaEnProcesoNoTraeResultadoNiError() {
        ImportacionDeListaServiceImpl servicio = servicioQueDejaElProcesamientoPendiente();
        servicio.iniciar(1L, ARCHIVO);

        ImportacionDeListaResponse ultima = servicio.ultima(1L).orElseThrow();
        assertThat(ultima.estado()).isEqualTo(EstadoDeImportacion.EN_PROCESO);
        assertThat(ultima.resultado()).isNull();
        assertThat(ultima.error()).isNull();
        assertThat(ultima.terminadaEn()).isNull();
    }

    @Test
    void unaImportacionEnProcesoDeMasDeDiezMinutosSeVenceYDejaSubirOtra() {
        ImportacionDeLista colgada = new ImportacionDeLista();
        colgada.setEstado(EstadoDeImportacion.EN_PROCESO);
        colgada.setIniciadaEn(INICIO.minus(Duration.ofMinutes(11)));
        Long idColgada = guardar(colgada).getId();
        when(lista.subir(any(), any(), any())).thenReturn(new SubidaDeListaResponse(1, 0, 0, 0, List.of()));

        ImportacionDeListaResponse nueva = servicioQueProcesaEnElActo().iniciar(1L, ARCHIVO);

        assertThat(nueva.id()).isNotEqualTo(idColgada);
        assertThat(guardadas.get(idColgada).getEstado()).isEqualTo(EstadoDeImportacion.FALLIDA);
        assertThat(guardadas.get(idColgada).getError())
                .isEqualTo("La lista tardó demasiado en procesarse. Subila de nuevo.");
    }

    @Test
    void laUltimaVenceUnaImportacionColgadaParaQueElPanelDejeDeEsperar() {
        ImportacionDeLista colgada = new ImportacionDeLista();
        colgada.setEstado(EstadoDeImportacion.EN_PROCESO);
        colgada.setIniciadaEn(INICIO.minus(Duration.ofMinutes(11)));
        guardar(colgada);

        ImportacionDeListaResponse ultima = servicio(pendientes::add).ultima(1L).orElseThrow();

        assertThat(ultima.estado()).isEqualTo(EstadoDeImportacion.FALLIDA);
    }

    @Test
    void siLaImportacionVencioAntesDeEmpezarNoCargaLaListaYQuedaVencida() {
        when(lista.subir(any(), any(), any())).thenReturn(new SubidaDeListaResponse(1, 1, 0, 0, List.of()));
        ImportacionDeListaServiceImpl servicio = servicioQueDejaElProcesamientoPendiente();
        Long id = servicio.iniciar(1L, ARCHIVO).id();
        reloj.avanzar(Duration.ofMinutes(11));
        servicio.ultima(1L);

        procesarLoPendiente();

        verify(lista, never()).subir(any(), any(), any());
        ImportacionDeLista importacion = guardadas.get(id);
        assertThat(importacion.getEstado()).isEqualTo(EstadoDeImportacion.FALLIDA);
        assertThat(importacion.getError()).isEqualTo(VENCIDA);
        assertThat(importacion.getArticulosEnLista()).isNull();
    }

    @Test
    void siLaImportacionVencioMientrasSeCargabaLaListaNoVuelveAQuedarTerminada() {
        ImportacionDeListaServiceImpl servicio = servicioQueDejaElProcesamientoPendiente();
        when(lista.subir(any(), any(), any())).thenAnswer(invocation -> {
            reloj.avanzar(Duration.ofMinutes(11));
            servicio.ultima(1L);
            return new SubidaDeListaResponse(1520, 37, 4, 2, List.of());
        });
        Long id = servicio.iniciar(1L, ARCHIVO).id();

        procesarLoPendiente();

        ImportacionDeLista importacion = guardadas.get(id);
        assertThat(importacion.getEstado()).isEqualTo(EstadoDeImportacion.FALLIDA);
        assertThat(importacion.getError()).isEqualTo(VENCIDA);
        assertThat(importacion.getArticulosEnLista()).isNull();
        assertThat(importacion.getPreciosActualizados()).isNull();
    }

    @Test
    void unErrorGraveDeLaJvmTambienDejaLaImportacionFallida() {
        when(lista.subir(any(), any(), any())).thenThrow(new OutOfMemoryError("Java heap space"));

        servicioQueProcesaEnElActo().iniciar(1L, ARCHIVO);

        ImportacionDeLista ultima = guardadas.values().iterator().next();
        assertThat(ultima.getEstado()).isEqualTo(EstadoDeImportacion.FALLIDA);
        assertThat(ultima.getError()).isEqualTo(ERROR_GENERICO);
    }

    @Test
    void unMensajeDeListaInvalidaMuyLargoSeRecortaAlLargoDeLaColumna() {
        when(lista.subir(any(), any(), any())).thenThrow(new ListaDelProveedorInvalidaException("x".repeat(800)));

        servicioQueProcesaEnElActo().iniciar(1L, ARCHIVO);

        ImportacionDeLista ultima = guardadas.values().iterator().next();
        assertThat(ultima.getEstado()).isEqualTo(EstadoDeImportacion.FALLIDA);
        assertThat(ultima.getError()).hasSize(500);
    }

    @Test
    void marcarInterrumpidasCorreSolaCuandoLaApiTerminaDeArrancar() throws NoSuchMethodException {
        EventListener escucha = ImportacionDeListaServiceImpl.class
                .getMethod("marcarInterrumpidas")
                .getAnnotation(EventListener.class);

        assertThat(escucha).isNotNull();
        assertThat(escucha.value()).containsExactly(ApplicationReadyEvent.class);
    }

    @Test
    void consultarElProgresoNoLeeTodoElHistorial() {
        yaHabia(EstadoDeImportacion.TERMINADA);
        yaHabia(EstadoDeImportacion.EN_PROCESO);
        ImportacionDeListaServiceImpl servicio = servicioQueProcesaEnElActo();

        assertThat(servicio.ultima(1L).orElseThrow().estado()).isEqualTo(EstadoDeImportacion.EN_PROCESO);
        reloj.avanzar(Duration.ofMinutes(11));
        assertThat(servicio.ultima(1L).orElseThrow().estado()).isEqualTo(EstadoDeImportacion.FALLIDA);

        verify(repositorio, never()).findAll();
    }
}
