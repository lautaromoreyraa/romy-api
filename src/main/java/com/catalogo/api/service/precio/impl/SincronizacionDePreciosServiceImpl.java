package com.catalogo.api.service.precio.impl;

import com.catalogo.api.config.PropiedadesDePlanillaDePrecios;
import com.catalogo.api.domain.BusinessConfig;
import com.catalogo.api.domain.Product;
import com.catalogo.api.domain.Proveedor;
import com.catalogo.api.dto.response.SincronizacionDePreciosResponse;
import com.catalogo.api.exception.PlanillaDePreciosException;
import com.catalogo.api.exception.PlanillaNoConfiguradaException;
import com.catalogo.api.exception.ProveedorSinPlanillaException;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.repository.BusinessConfigRepository;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.repository.ProveedorRepository;
import com.catalogo.api.service.precio.DescargaDePlanillaService;
import com.catalogo.api.service.precio.SincronizacionDePreciosService;
import com.catalogo.api.util.CsvUtil;
import com.catalogo.api.util.PrecioPublicoUtil;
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
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
public class SincronizacionDePreciosServiceImpl implements SincronizacionDePreciosService {

    private static final BigDecimal PRECIO_MAXIMO = new BigDecimal("99999999.99");
    private static final long PROVEEDOR_PRINCIPAL = 1L;

    private final ProductRepository productRepository;
    private final DescargaDePlanillaService descargaDePlanillaService;
    private final PropiedadesDePlanillaDePrecios propiedades;
    private final Clock reloj;
    private final ProveedorRepository proveedores;
    private final TransactionOperations transacciones;
    private final BusinessConfigRepository businessConfigRepository;
    private final Executor ejecutor;

    private final AtomicBoolean enCurso = new AtomicBoolean(false);
    private final ReentrantLock bloqueo = new ReentrantLock();
    private volatile Instant ultimoIntento;

    private record PrecioCalculado(BigDecimal costo, BigDecimal precio) {
    }

    private record Planilla(Map<String, PrecioCalculado> precios, Map<String, String> codigosOriginales, List<Integer> filasInvalidas) {
    }

    @Autowired
    public SincronizacionDePreciosServiceImpl(
            ProductRepository productRepository,
            DescargaDePlanillaService descargaDePlanillaService,
            PropiedadesDePlanillaDePrecios propiedades,
            Clock reloj,
            ProveedorRepository proveedores,
            TransactionOperations transacciones,
            BusinessConfigRepository businessConfigRepository,
            @Qualifier("ejecutorDePrecios") Executor ejecutor) {
        this.productRepository = productRepository;
        this.descargaDePlanillaService = descargaDePlanillaService;
        this.propiedades = propiedades;
        this.reloj = reloj;
        this.proveedores = proveedores;
        this.transacciones = transaccionesAisladas(transacciones);
        this.businessConfigRepository = businessConfigRepository;
        this.ejecutor = ejecutor;
    }

    public SincronizacionDePreciosServiceImpl(
            ProductRepository productRepository,
            DescargaDePlanillaService descargaDePlanillaService,
            PropiedadesDePlanillaDePrecios propiedades,
            Clock reloj,
            ProveedorRepository proveedores,
            TransactionOperations transacciones) {
        this(productRepository, descargaDePlanillaService, propiedades, reloj, proveedores, transacciones, null, Runnable::run);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void copiarPlanillaInicial() {
        if (!propiedades.configurada()) {
            return;
        }
        transacciones.executeWithoutResult(estado -> proveedores.findById(PROVEEDOR_PRINCIPAL)
                .filter(proveedor -> proveedor.getUrlDePlanilla() == null || proveedor.getUrlDePlanilla().isBlank())
                .ifPresent(proveedor -> proveedor.setUrlDePlanilla(propiedades.url().strip())));
    }

    @Override
    public List<SincronizacionDePreciosResponse> sincronizar(Long proveedorId) {
        bloqueo.lock();
        try {
            return ejecutarSincronizacion(proveedorId);
        } finally {
            bloqueo.unlock();
        }
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void sincronizarSiVencio() {
        if (!vencio() || !enCurso.compareAndSet(false, true)) {
            return;
        }
        try {
            ejecutor.execute(() -> {
                bloqueo.lock();
                try {
                    if (vencio()) {
                        ejecutarSincronizacion(null);
                    }
                } catch (PlanillaNoConfiguradaException e) {
                    log.debug("Ningún proveedor tiene planilla de precios");
                } catch (RuntimeException e) {
                    log.warn("No se pudieron actualizar los precios desde la planilla: {}", e.getMessage());
                } finally {
                    bloqueo.unlock();
                    enCurso.set(false);
                }
            });
        } catch (RuntimeException e) {
            enCurso.set(false);
            throw e;
        }
    }

    private List<SincronizacionDePreciosResponse> ejecutarSincronizacion(Long proveedorId) {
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
            throw new PlanillaDePreciosException("No se pudieron sincronizar las planillas de precios", primerError);
        }
        return resultados;
    }

    private static Optional<String> urlDePlanilla(Proveedor proveedor) {
        if (proveedor.getUrlDePlanilla() != null && !proveedor.getUrlDePlanilla().isBlank()) {
            return Optional.of(proveedor.getUrlDePlanilla());
        }
        return Optional.empty();
    }

    private SincronizacionDePreciosResponse sincronizar(Proveedor proveedor, String url) {
        String csv = descargaDePlanillaService.descargar(url);
        Planilla planilla = interpretar(csv, margen());
        return transacciones.execute(estado -> aplicar(proveedor, planilla));
    }

    private SincronizacionDePreciosResponse aplicar(Proveedor proveedor, Planilla planilla) {
        List<Product> porGuardar = new ArrayList<>();
        int actualizados = 0;
        int sinCambios = 0;
        Map<String, Boolean> codigosConProducto = new LinkedHashMap<>();
        for (Product producto : productRepository.findByProveedorIdAndCodeIsNotNull(proveedor.getId())) {
            String clave = clave(producto.getCode());
            PrecioCalculado calculado = planilla.precios().get(clave);
            if (calculado == null) {
                continue;
            }
            codigosConProducto.put(clave, true);
            boolean costoCambio = producto.getCosto() == null || producto.getCosto().compareTo(calculado.costo()) != 0;
            if (producto.isPrecioEditadoAMano()) {
                if (costoCambio) {
                    producto.setCosto(calculado.costo());
                    porGuardar.add(producto);
                }
                sinCambios++;
                continue;
            }
            boolean precioCambio = producto.getPrice() == null || producto.getPrice().compareTo(calculado.precio()) != 0;
            if (precioCambio) {
                producto.setPrice(calculado.precio());
                producto.setCosto(calculado.costo());
                porGuardar.add(producto);
                actualizados++;
            } else {
                if (costoCambio) {
                    producto.setCosto(calculado.costo());
                    porGuardar.add(producto);
                }
                sinCambios++;
            }
        }
        if (!porGuardar.isEmpty()) {
            productRepository.saveAll(porGuardar);
        }
        if (actualizados > 0 && businessConfigRepository != null) {
            businessConfigRepository.findFirstByOrderByIdAsc()
                    .ifPresent(config -> config.setPreciosActualizadosEn(reloj.instant()));
        }

        List<String> codigosSinProducto = planilla.precios().keySet().stream()
                .filter(clave -> !codigosConProducto.containsKey(clave))
                .map(clave -> planilla.codigosOriginales().get(clave))
                .toList();

        return new SincronizacionDePreciosResponse(
                proveedor.getId(), proveedor.getNombre(), actualizados, sinCambios, codigosSinProducto, planilla.filasInvalidas());
    }

    private BigDecimal margen() {
        if (businessConfigRepository == null) {
            return BigDecimal.ZERO;
        }
        return businessConfigRepository.findFirstByOrderByIdAsc()
                .map(BusinessConfig::getMargenPorcentaje)
                .orElse(BigDecimal.ZERO);
    }

    private boolean vencio() {
        Instant ultimo = ultimoIntento;
        return ultimo == null || reloj.instant().isAfter(ultimo.plus(propiedades.vigencia()));
    }

    private Planilla interpretar(String csv, BigDecimal margen) {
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

        Map<String, PrecioCalculado> precios = new LinkedHashMap<>();
        Map<String, String> originales = new LinkedHashMap<>();
        List<Integer> invalidas = new ArrayList<>();

        for (int i = 1; i < filas.size(); i++) {
            List<String> fila = filas.get(i);
            int numeroDeFila = i + 1;
            if (fila.stream().allMatch(String::isBlank)) {
                continue;
            }
            String codigo = celda(fila, columnaCodigo).strip();
            Optional<BigDecimal> costo = PrecioUtil.interpretar(celda(fila, columnaPrecio));
            Optional<BigDecimal> precio = costo
                    .map(valor -> PrecioPublicoUtil.calcular(valor, margen))
                    .filter(valor -> valor.compareTo(PRECIO_MAXIMO) <= 0);
            String clave = clave(codigo);

            if (codigo.isEmpty() || precio.isEmpty() || precios.containsKey(clave)) {
                invalidas.add(numeroDeFila);
                continue;
            }
            precios.put(clave, new PrecioCalculado(costo.get(), precio.get()));
            originales.put(clave, codigo);
        }
        return new Planilla(precios, originales, invalidas);
    }

    private static TransactionOperations transaccionesAisladas(TransactionOperations base) {
        if (base instanceof TransactionTemplate template && template.getTransactionManager() != null) {
            TransactionTemplate aislada = new TransactionTemplate(template.getTransactionManager());
            aislada.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            return aislada;
        }
        return base;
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
