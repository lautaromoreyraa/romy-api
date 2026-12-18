package com.catalogo.api.service.listaDelProveedor.impl;

import com.catalogo.api.domain.ImportacionDeLista;
import com.catalogo.api.dto.response.ImportacionDeListaResponse;
import com.catalogo.api.dto.response.SubidaDeListaResponse;
import com.catalogo.api.enumeration.EstadoDeImportacion;
import com.catalogo.api.exception.ConflictException;
import com.catalogo.api.exception.ListaDelProveedorInvalidaException;
import com.catalogo.api.repository.ImportacionDeListaRepository;
import com.catalogo.api.service.listaDelProveedor.ImportacionDeListaService;
import com.catalogo.api.service.listaDelProveedor.ListaDelProveedorService;
import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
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
    private final ListaDelProveedorService lista;
    private final Executor ejecutor;
    private final Clock reloj;

    public ImportacionDeListaServiceImpl(
            ImportacionDeListaRepository repositorio,
            ListaDelProveedorService lista,
            @Qualifier("ejecutorDeListas") Executor ejecutor,
            Clock reloj) {
        this.repositorio = repositorio;
        this.lista = lista;
        this.ejecutor = ejecutor;
        this.reloj = reloj;
    }

    @Override
    public synchronized ImportacionDeListaResponse iniciar(byte[] archivo) {
        if (repositorio.existsByEstado(EstadoDeImportacion.EN_PROCESO)) {
            vencerLasColgadas();
            if (repositorio.existsByEstado(EstadoDeImportacion.EN_PROCESO)) {
                throw new ConflictException(YA_HAY_UNA);
            }
        }
        ImportacionDeLista guardada = repositorio.save(ImportacionDeLista.builder()
                .estado(EstadoDeImportacion.EN_PROCESO)
                .iniciadaEn(reloj.instant())
                .build());
        Long id = guardada.getId();
        ejecutor.execute(() -> procesar(id, archivo));
        return aRespuesta(guardada);
    }

    @Override
    public Optional<ImportacionDeListaResponse> ultima() {
        vencerLasColgadas();
        return repositorio.findFirstByOrderByIdDesc().map(ImportacionDeListaServiceImpl::aRespuesta);
    }

    @Override
    @EventListener(ApplicationReadyEvent.class)
    public void marcarInterrumpidas() {
        repositorio.findAll().stream()
                .filter(importacion -> importacion.getEstado() == EstadoDeImportacion.EN_PROCESO)
                .forEach(importacion -> fallar(importacion.getId(), INTERRUMPIDA));
    }

    private void procesar(Long id, byte[] archivo) {
        vencerLasColgadas();
        if (repositorio.findById(id).filter(importacion -> importacion.getEstado() == EstadoDeImportacion.EN_PROCESO).isEmpty()) {
            return;
        }
        SubidaDeListaResponse resultado;
        try {
            resultado = lista.subir(new ByteArrayInputStream(archivo));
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
        Instant limite = reloj.instant().minus(TIEMPO_MAXIMO);
        repositorio.findAll().stream()
                .filter(importacion -> importacion.getEstado() == EstadoDeImportacion.EN_PROCESO)
                .filter(importacion -> importacion.getIniciadaEn() != null && importacion.getIniciadaEn().isBefore(limite))
                .forEach(importacion -> fallar(importacion.getId(), VENCIDA));
    }

    private synchronized void terminar(Long id, SubidaDeListaResponse resultado) {
        vencerLasColgadas();
        repositorio.findById(id).filter(importacion -> importacion.getEstado() == EstadoDeImportacion.EN_PROCESO).ifPresent(importacion -> {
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

    private static ImportacionDeListaResponse aRespuesta(ImportacionDeLista importacion) {
        SubidaDeListaResponse resultado = importacion.getEstado() == EstadoDeImportacion.TERMINADA
                ? new SubidaDeListaResponse(
                        valor(importacion.getArticulosEnLista()),
                        valor(importacion.getPreciosActualizados()),
                        valor(importacion.getPreciosSinCambios()),
                        valor(importacion.getProductosFueraDeLaLista()),
                        filas(importacion.getFilasInvalidas()))
                : null;
        return new ImportacionDeListaResponse(importacion.getId(), importacion.getEstado(), importacion.getIniciadaEn(),
                importacion.getTerminadaEn(), resultado, importacion.getError());
    }

    private static int valor(Integer numero) {
        return numero == null ? 0 : numero;
    }

    private static List<Integer> filas(String texto) {
        if (texto == null || texto.isBlank()) {
            return List.of();
        }
        return Arrays.stream(texto.split(",")).map(String::strip).map(Integer::valueOf).toList();
    }
}
