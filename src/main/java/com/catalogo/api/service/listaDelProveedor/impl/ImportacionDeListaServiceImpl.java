package com.catalogo.api.service.listaDelProveedor.impl;

import com.catalogo.api.domain.ImportacionDeLista;
import com.catalogo.api.domain.Proveedor;
import com.catalogo.api.dto.response.ImportacionDeListaResponse;
import com.catalogo.api.dto.response.SubidaDeListaResponse;
import com.catalogo.api.enumeration.EstadoDeImportacion;
import com.catalogo.api.exception.ConflictException;
import com.catalogo.api.exception.ImportacionVencidaException;
import com.catalogo.api.exception.ListaDelProveedorInvalidaException;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.mapper.listaDelProveedor.ImportacionDeListaMapper;
import com.catalogo.api.repository.ImportacionDeListaRepository;
import com.catalogo.api.repository.ProveedorRepository;
import com.catalogo.api.service.listaDelProveedor.ImportacionDeListaService;
import com.catalogo.api.service.listaDelProveedor.ListaDelProveedorService;
import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class ImportacionDeListaServiceImpl implements ImportacionDeListaService {

    private static final String YA_HAY_UNA = "Ya se está procesando una lista. Esperá a que termine.";
    private static final String ERROR_INESPERADO = "No se pudo procesar la lista. Probá de nuevo.";
    private static final String INTERRUMPIDA = "La API se reinició mientras se procesaba la lista. Subila de nuevo.";
    private static final String VENCIDA = "La lista tardó demasiado en procesarse. Subila de nuevo.";
    private static final Duration TIEMPO_MAXIMO = Duration.ofMinutes(10);
    private static final int LARGO_ERROR = 500;

    private final ImportacionDeListaRepository repositorio;
    private final ProveedorRepository proveedores;
    private final ListaDelProveedorService lista;
    private final Executor ejecutor;
    private final Clock reloj;
    private final ImportacionDeListaMapper mapper;
    private final Map<Long, Thread> hilos = new ConcurrentHashMap<>();

    public ImportacionDeListaServiceImpl(
            ImportacionDeListaRepository repositorio,
            ListaDelProveedorService lista,
            @Qualifier("ejecutorDeListas") Executor ejecutor,
            Clock reloj,
            ImportacionDeListaMapper mapper,
            ProveedorRepository proveedores) {
        this.repositorio = repositorio;
        this.proveedores = proveedores;
        this.lista = lista;
        this.ejecutor = ejecutor;
        this.reloj = reloj;
        this.mapper = mapper;
    }

    @Override
    public synchronized ImportacionDeListaResponse iniciar(Long proveedorId, byte[] archivo) {
        if (!proveedores.existsById(proveedorId)) {
            throw new ResourceNotFoundException("Proveedor inexistente: " + proveedorId);
        }
        if (repositorio.existsByEstado(EstadoDeImportacion.EN_PROCESO) && hayImportacionVigente()) {
            throw new ConflictException(YA_HAY_UNA);
        }
        ImportacionDeLista guardada = repositorio.save(ImportacionDeLista.builder()
                .proveedor(Proveedor.builder().id(proveedorId).build())
                .estado(EstadoDeImportacion.EN_PROCESO)
                .iniciadaEn(reloj.instant())
                .build());
        Long id = guardada.getId();
        ejecutor.execute(() -> {
            hilos.put(id, Thread.currentThread());
            try {
                procesar(proveedorId, id, archivo);
            } finally {
                hilos.remove(id);
            }
        });
        return aRespuesta(guardada);
    }

    @Override
    public Optional<ImportacionDeListaResponse> ultima(Long proveedorId) {
        Optional<ImportacionDeLista> encontrada = repositorio.findFirstByProveedorIdOrderByIdDesc(proveedorId);
        if (encontrada.isEmpty()) {
            return Optional.empty();
        }
        ImportacionDeLista importacion = encontrada.get();
        if (estaVencida(importacion, reloj.instant().minus(TIEMPO_MAXIMO))) {
            vencer(importacion);
            importacion = repositorio.findFirstByProveedorIdOrderByIdDesc(proveedorId).orElse(importacion);
        }
        return Optional.of(aRespuesta(importacion));
    }

    @Override
    @EventListener(ApplicationReadyEvent.class)
    public void marcarInterrumpidas() {
        repositorio.findAll().stream()
                .filter(importacion -> importacion.getEstado() == EstadoDeImportacion.EN_PROCESO)
                .forEach(importacion -> fallar(importacion.getId(), INTERRUMPIDA));
    }

    private void procesar(Long proveedorId, Long id, byte[] archivo) {
        vencerLasColgadas();
        if (repositorio.findById(id).filter(importacion -> importacion.getEstado() == EstadoDeImportacion.EN_PROCESO).isEmpty()) {
            return;
        }
        SubidaDeListaResponse resultado;
        try {
            resultado = lista.subir(proveedorId, new ByteArrayInputStream(archivo), id);
        } catch (ImportacionVencidaException e) {
            return;
        } catch (ListaDelProveedorInvalidaException e) {
            fallar(id, e.getMessage());
            return;
        } catch (Throwable e) {
            log.error("No se pudo procesar la importación de lista {}", id, e);
            fallar(id, ERROR_INESPERADO);
            return;
        }
        try {
            terminar(id, resultado);
        } catch (RuntimeException e) {
            log.error("No se pudo guardar el resultado de la importación de lista {}", id, e);
            fallar(id, ERROR_INESPERADO);
        }
    }

    private synchronized void vencerLasColgadas() {
        if (repositorio.existsByEstado(EstadoDeImportacion.EN_PROCESO)) {
            hayImportacionVigente();
        }
    }

    private synchronized boolean hayImportacionVigente() {
        Instant limite = reloj.instant().minus(TIEMPO_MAXIMO);
        boolean vigente = false;
        for (ImportacionDeLista importacion : repositorio.findAll()) {
            if (importacion.getEstado() != EstadoDeImportacion.EN_PROCESO) {
                continue;
            }
            if (estaVencida(importacion, limite)) {
                vencer(importacion);
            } else {
                vigente = true;
            }
        }
        return vigente;
    }

    private static boolean estaVencida(ImportacionDeLista importacion, Instant limite) {
        return importacion.getEstado() == EstadoDeImportacion.EN_PROCESO
                && importacion.getIniciadaEn() != null
                && importacion.getIniciadaEn().isBefore(limite);
    }

    private synchronized void vencer(ImportacionDeLista importacion) {
        Long id = importacion.getId();
        Thread hilo = hilos.get(id);
        if (hilo != null && hilo != Thread.currentThread()) {
            hilo.interrupt();
        }
        fallar(id, VENCIDA);
    }

    private synchronized void terminar(Long id, SubidaDeListaResponse resultado) {
        vencerLasColgadas();
        Instant limite = reloj.instant().minus(TIEMPO_MAXIMO);
        repositorio.findById(id).filter(importacion -> importacion.getEstado() == EstadoDeImportacion.EN_PROCESO).ifPresent(importacion -> {
            if (estaVencida(importacion, limite)) {
                fallar(id, VENCIDA);
                return;
            }
            importacion.setEstado(EstadoDeImportacion.TERMINADA);
            importacion.setTerminadaEn(reloj.instant());
            importacion.setArticulosEnLista(resultado.articulosEnLista());
            importacion.setPreciosActualizados(resultado.preciosActualizados());
            importacion.setPreciosSinCambios(resultado.preciosSinCambios());
            importacion.setProductosFueraDeLaLista(resultado.productosFueraDeLaLista());
            importacion.setFilasInvalidas(resultado.filasInvalidas().stream()
                    .map(String::valueOf)
                    .collect(Collectors.joining(",")));
            repositorio.save(importacion);
        });
    }

    private synchronized void fallar(Long id, String mensaje) {
        try {
            if (repositorio.estaBloqueada(id)) {
                return;
            }
            repositorio.findById(id).filter(importacion -> importacion.getEstado() == EstadoDeImportacion.EN_PROCESO).ifPresent(importacion -> {
                importacion.setEstado(EstadoDeImportacion.FALLIDA);
                importacion.setTerminadaEn(reloj.instant());
                importacion.setError(mensaje.length() > LARGO_ERROR ? mensaje.substring(0, LARGO_ERROR) : mensaje);
                repositorio.save(importacion);
            });
        } catch (RuntimeException e) {
            log.error("No se pudo marcar como fallida la importación de lista {}", id, e);
        }
    }

    private ImportacionDeListaResponse aRespuesta(ImportacionDeLista importacion) {
        SubidaDeListaResponse resultado = importacion.getEstado() == EstadoDeImportacion.TERMINADA
                ? mapper.aResultado(importacion)
                : null;
        return mapper.aRespuesta(importacion, resultado);
    }
}
