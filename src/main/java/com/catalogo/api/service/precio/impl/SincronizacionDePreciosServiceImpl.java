package com.catalogo.api.service.precio.impl;

import com.catalogo.api.config.PropiedadesDePlanillaDePrecios;
import com.catalogo.api.domain.Product;
import com.catalogo.api.domain.Proveedor;
import com.catalogo.api.dto.response.SincronizacionDePreciosResponse;
import com.catalogo.api.exception.PlanillaDePreciosException;
import com.catalogo.api.exception.PlanillaNoConfiguradaException;
import com.catalogo.api.exception.ProveedorSinPlanillaException;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.repository.ProveedorRepository;
import com.catalogo.api.service.precio.DescargaDePlanillaService;
import com.catalogo.api.service.precio.SincronizacionDePreciosService;
import com.catalogo.api.util.CsvUtil;
import com.catalogo.api.util.PrecioUtil;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

@Slf4j
@Service
@RequiredArgsConstructor
public class SincronizacionDePreciosServiceImpl implements SincronizacionDePreciosService {

    private static final BigDecimal PRECIO_MAXIMO = new BigDecimal("99999999.99");

    private final ProductRepository productRepository;
    private final DescargaDePlanillaService descargaDePlanillaService;
    private final PropiedadesDePlanillaDePrecios propiedades;
    private final Clock reloj;
    private final ProveedorRepository proveedores;
    private final TransactionOperations transacciones;

    private final AtomicBoolean enCurso = new AtomicBoolean(false);
    private volatile Instant ultimoIntento;
    private record Planilla(Map<String, BigDecimal> precios, Map<String, String> codigosOriginales, List<Integer> filasInvalidas) {
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public List<SincronizacionDePreciosResponse> sincronizar(Long proveedorId) {
        if (proveedorId != null) {
            Proveedor proveedor = proveedores.findById(proveedorId)
                    .orElseThrow(() -> new ResourceNotFoundException("Proveedor inexistente: " + proveedorId));
            String url = urlDePlanilla(proveedor).orElseThrow(ProveedorSinPlanillaException::new);
            return List.of(sincronizar(proveedor, url));
        }
        ultimoIntento = reloj.instant();
        List<SincronizacionDePreciosResponse> resultados = new ArrayList<>();
        RuntimeException primerError = null;
        boolean algunaSalioBien = false;
        for (Proveedor proveedor : proveedores.findAllByOrderByNombreAsc()) {
            Optional<String> url = urlDePlanilla(proveedor);
            if (url.isEmpty()) {
                continue;
            }
            try {
                resultados.add(sincronizar(proveedor, url.get()));
                algunaSalioBien = true;
            } catch (RuntimeException e) {
                log.warn("Falló la planilla del proveedor {}: {}", proveedor.getId(), e.getClass().getSimpleName());
                primerError = primerError == null ? e : primerError;
                resultados.add(new SincronizacionDePreciosResponse(proveedor.getId(), proveedor.getNombre(),
                        0, 0, List.of(), List.of(), "No se pudo sincronizar la planilla"));
            }
        }
        if (resultados.isEmpty()) {
            throw new PlanillaNoConfiguradaException();
        }
        if (!algunaSalioBien) {
            throw primerError;
        }
        return resultados;
    }

    private Optional<String> urlDePlanilla(Proveedor proveedor) {
        if (proveedor.getUrlDePlanilla() != null && !proveedor.getUrlDePlanilla().isBlank()) {
            return Optional.of(proveedor.getUrlDePlanilla());
        }
        return proveedor.getId() == 1L && propiedades.configurada() ? Optional.of(propiedades.url()) : Optional.empty();
    }

    private SincronizacionDePreciosResponse sincronizar(Proveedor proveedor, String url) {
        Planilla planilla = interpretar(descargaDePlanillaService.descargar(url));

        return transacciones.execute(estado -> aplicar(proveedor, planilla));
    }

    private SincronizacionDePreciosResponse aplicar(Proveedor proveedor, Planilla planilla) {
        List<Product> cambiados = new ArrayList<>();
        int sinCambios = 0;
        Map<String, Boolean> codigosConProducto = new LinkedHashMap<>();
        for (Product producto : productRepository.findByProveedorIdAndCodeIsNotNull(proveedor.getId())) {
            String clave = clave(producto.getCode());
            BigDecimal precio = planilla.precios().get(clave);
            if (precio == null) {
                continue;
            }
            codigosConProducto.put(clave, true);
            if (producto.getPrice() != null && producto.getPrice().compareTo(precio) == 0) {
                sinCambios++;
            } else {
                cambiados.add(producto);
                producto.setPrice(precio);
            }
        }
        if (!cambiados.isEmpty()) {
            productRepository.saveAll(cambiados);
        }

        List<String> codigosSinProducto = planilla.precios().keySet().stream()
                .filter(clave -> !codigosConProducto.containsKey(clave))
                .map(clave -> planilla.codigosOriginales().get(clave))
                .toList();

        return new SincronizacionDePreciosResponse(
                proveedor.getId(), proveedor.getNombre(), cambiados.size(), sinCambios, codigosSinProducto, planilla.filasInvalidas());
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void sincronizarSiVencio() {
        if (!vencio()) {
            return;
        }
        if (!enCurso.compareAndSet(false, true)) {
            return;
        }
        try {
            if (vencio()) {
                sincronizar(null);
            }
        } catch (PlanillaNoConfiguradaException e) {
            log.debug("Ningún proveedor tiene planilla de precios");
        } catch (RuntimeException e) {
            log.warn("No se pudieron actualizar los precios desde la planilla: {}", e.getMessage());
        } finally {
            enCurso.set(false);
        }
    }

    private boolean vencio() {
        Instant ultimo = ultimoIntento;
        return ultimo == null || reloj.instant().isAfter(ultimo.plus(propiedades.vigencia()));
    }

    private Planilla interpretar(String csv) {
        List<List<String>> filas = CsvUtil.leer(csv);
        if (filas.isEmpty()) {
            throw new PlanillaDePreciosException("La planilla de precios está vacía");
        }

        List<String> encabezado = filas.getFirst();
        int columnaCodigo = columna(encabezado, "codigo");
        int columnaPrecio = columna(encabezado, "precio");
        if (columnaCodigo < 0 || columnaPrecio < 0) {
            throw new PlanillaDePreciosException("La planilla de precios tiene que tener las columnas Código y Precio");
        }

        Map<String, BigDecimal> precios = new LinkedHashMap<>();
        Map<String, String> originales = new LinkedHashMap<>();
        List<Integer> invalidas = new ArrayList<>();

        for (int i = 1; i < filas.size(); i++) {
            List<String> fila = filas.get(i);
            int numeroDeFila = i + 1;
            if (fila.stream().allMatch(String::isBlank)) {
                continue;
            }
            String codigo = celda(fila, columnaCodigo).strip();
            Optional<BigDecimal> precio = PrecioUtil.interpretar(celda(fila, columnaPrecio))
                    .filter(valor -> valor.compareTo(PRECIO_MAXIMO) <= 0);
            String clave = clave(codigo);

            if (codigo.isEmpty() || precio.isEmpty() || precios.containsKey(clave)) {
                invalidas.add(numeroDeFila);
                continue;
            }
            precios.put(clave, precio.get());
            originales.put(clave, codigo);
        }
        return new Planilla(precios, originales, invalidas);
    }

    private static int columna(List<String> encabezado, String nombre) {
        for (int i = 0; i < encabezado.size(); i++) {
            if (sinTildes(encabezado.get(i)).equals(nombre)) {
                return i;
            }
        }
        return -1;
    }

    private static String celda(List<String> fila, int indice) {
        return indice < fila.size() ? fila.get(indice) : "";
    }

    private static String clave(String codigo) {
        return codigo.strip().toUpperCase(Locale.ROOT);
    }

    private static String sinTildes(String texto) {
        return Normalizer.normalize(texto.strip(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
