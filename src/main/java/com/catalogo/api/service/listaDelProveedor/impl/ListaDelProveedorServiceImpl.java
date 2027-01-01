package com.catalogo.api.service.listaDelProveedor.impl;

import com.catalogo.api.domain.ArticuloDeProveedor;
import com.catalogo.api.domain.BusinessConfig;
import com.catalogo.api.domain.Category;
import com.catalogo.api.domain.Product;
import com.catalogo.api.dto.request.CargaDeArticulosRequest;
import com.catalogo.api.dto.response.ArticuloDeProveedorResponse;
import com.catalogo.api.dto.response.CargaDeArticulosResponse;
import com.catalogo.api.dto.response.PaginaDeArticulosResponse;
import com.catalogo.api.dto.response.SubidaDeListaResponse;
import com.catalogo.api.enumeration.EstadoDeImportacion;
import com.catalogo.api.exception.CampoInvalidoException;
import com.catalogo.api.exception.ImportacionVencidaException;
import com.catalogo.api.exception.InvalidReferenceException;
import com.catalogo.api.exception.ListaDelProveedorInvalidaException;
import com.catalogo.api.mapper.listaDelProveedor.ImportacionDeListaMapper;
import com.catalogo.api.repository.ArticuloDeProveedorRepository;
import com.catalogo.api.repository.BusinessConfigRepository;
import com.catalogo.api.repository.CategoryRepository;
import com.catalogo.api.repository.ImportacionDeListaRepository;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.service.foto.FotosDeProveedorService;
import com.catalogo.api.service.listaDelProveedor.ListaDelProveedorService;
import com.catalogo.api.util.FilaDeLista;
import com.catalogo.api.util.LecturaDeLista;
import com.catalogo.api.util.ListaDelProveedorUtil;
import com.catalogo.api.util.NombreDeProductoUtil;
import com.catalogo.api.util.PrecioPublicoUtil;
import jakarta.persistence.criteria.Predicate;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ListaDelProveedorServiceImpl implements ListaDelProveedorService {

    private static final int LARGO_NOMBRE = 150;
    private static final BigDecimal PRECIO_MAXIMO = new BigDecimal("99999999.99");
    private static final int FILAS_INVALIDAS_INFORMADAS = 200;
    private static final Duration TIEMPO_MAXIMO = Duration.ofMinutes(10);

    private record PrecioCalculado(BigDecimal costo, BigDecimal precio) {
    }

    private final ArticuloDeProveedorRepository articuloRepository;
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final BusinessConfigRepository businessConfigRepository;
    private final FotosDeProveedorService fotosDeProveedor;
    private final ImportacionDeListaRepository importacionRepository;
    private final ImportacionDeListaMapper mapper;
    private final Clock reloj;

    @Override
    @Transactional
    public SubidaDeListaResponse subir(Long proveedorId, InputStream archivo, Long importacionId) {
        LecturaDeLista lectura = ListaDelProveedorUtil.leer(archivo);
        if (importacionId != null) {
            Instant limite = reloj.instant().minus(TIEMPO_MAXIMO);
            importacionRepository.buscarBloqueada(importacionId)
                    .filter(importacion -> proveedorId.equals(importacion.getProveedor().getId()))
                    .filter(importacion -> importacion.getEstado() == EstadoDeImportacion.EN_PROCESO)
                    .filter(importacion -> importacion.getIniciadaEn() != null && !importacion.getIniciadaEn().isBefore(limite))
                    .orElseThrow(ImportacionVencidaException::new);
        }

        BigDecimal margen = margen();
        List<Integer> invalidas = new ArrayList<>(lectura.filasInvalidas());
        List<FilaDeLista> validas = new ArrayList<>();
        Map<String, PrecioCalculado> precios = new HashMap<>();
        for (FilaDeLista fila : lectura.filas()) {
            BigDecimal precio = PrecioPublicoUtil.calcular(fila.precioConIva(), margen);
            if (precio.compareTo(PRECIO_MAXIMO) > 0) {
                invalidas.add(fila.numeroDeFila());
                continue;
            }
            validas.add(fila);
            precios.put(fila.codigo().toLowerCase(Locale.ROOT), new PrecioCalculado(fila.precioConIva(), precio));
        }
        if (validas.isEmpty()) {
            throw new ListaDelProveedorInvalidaException("La lista no tiene ningún artículo válido.");
        }
        articuloRepository.reemplazarLista(proveedorId, validas);
        int actualizados = 0;
        int sinCambios = 0;
        int fuera = 0;
        for (Product producto : productRepository.findByProveedorIdAndCodeIsNotNull(proveedorId)) {
            String codigo = producto.getCode().strip();
            PrecioCalculado calculado = precios.get(codigo.toLowerCase(Locale.ROOT));
            if (calculado == null) {
                fuera++;
                continue;
            }
            producto.setCosto(calculado.costo());
            if (producto.isPrecioEditadoAMano()) {
                sinCambios++;
            } else if (producto.getPrice() == null || producto.getPrice().compareTo(calculado.precio()) != 0) {
                producto.setPrice(calculado.precio());
                actualizados++;
            } else {
                sinCambios++;
            }
        }
        marcarPreciosActualizados();
        return mapper.aResultado(validas.size(), actualizados, sinCambios, fuera,
                invalidas.stream().sorted().limit(FILAS_INVALIDAS_INFORMADAS).toList());
    }

    @Override
    @Transactional(readOnly = true)
    public PaginaDeArticulosResponse buscar(Long proveedorId, String buscar, int pagina, int tamanio) {
        Page<ArticuloDeProveedor> encontrados = articuloRepository.findAll(
                filtro(buscar).and((raiz, consulta, cb) -> cb.equal(raiz.get("proveedor").get("id"), proveedorId)),
                PageRequest.of(pagina, tamanio, Sort.by("descripcion", "codigo")));
        Set<String> cargados = productRepository.findByProveedorIdAndCodeIn(proveedorId,
                        encontrados.getContent().stream().map(ArticuloDeProveedor::getCodigo).toList())
                .stream()
                .map(producto -> producto.getCode().strip().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        BigDecimal margen = margen();
        List<ArticuloDeProveedorResponse> articulos = encontrados.getContent().stream()
                .map(articulo -> new ArticuloDeProveedorResponse(
                        articulo.getCodigo(),
                        articulo.getDescripcion(),
                        articulo.getEan(),
                        articulo.getPrecioConIva(),
                        PrecioPublicoUtil.calcular(articulo.getPrecioConIva(), margen),
                        cargados.contains(articulo.getCodigo().toLowerCase(Locale.ROOT))))
                .toList();
        return new PaginaDeArticulosResponse(articulos, encontrados.getTotalElements());
    }

    @Override
    @Transactional
    public CargaDeArticulosResponse cargar(CargaDeArticulosRequest request) {
        Category categoria = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new InvalidReferenceException("Category not found: " + request.categoryId()));
        List<String> codigos = request.codigos().stream()
                .filter(codigo -> codigo != null && !codigo.isBlank())
                .map(String::strip)
                .collect(Collectors.toCollection(LinkedHashSet::new))
                .stream()
                .toList();
        Map<String, ArticuloDeProveedor> articulos = articuloRepository.findByProveedorIdAndCodigoIn(request.proveedorId(), codigos).stream()
                .collect(Collectors.toMap(
                        articulo -> articulo.getCodigo().strip().toLowerCase(Locale.ROOT),
                        Function.identity(),
                        (primero, segundo) -> primero));
        Set<String> cargados = productRepository.findByProveedorIdAndCodeIn(request.proveedorId(), codigos).stream()
                .map(producto -> producto.getCode().strip().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());

        BigDecimal margen = margen();
        int orden = productRepository.findMaxDisplayOrderByCategoryId(categoria.getId()) + 1;
        List<String> yaCargados = new ArrayList<>();
        List<String> noEstan = new ArrayList<>();
        List<Product> nuevos = new ArrayList<>();
        for (String codigo : codigos) {
            String clave = codigo.toLowerCase(Locale.ROOT);
            if (!cargados.add(clave)) {
                yaCargados.add(codigo);
                continue;
            }
            ArticuloDeProveedor articulo = articulos.get(clave);
            if (articulo == null) {
                noEstan.add(codigo);
                continue;
            }
            nuevos.add(Product.builder()
                    .proveedor(articulo.getProveedor())
                    .code(articulo.getCodigo())
                    .name(nombre(articulo))
                    .costo(articulo.getPrecioConIva())
                    .price(PrecioPublicoUtil.calcular(articulo.getPrecioConIva(), margen))
                    .precioEditadoAMano(false)
                    .category(categoria)
                    .active(true)
                    .displayOrder(orden++)
                    .build());
        }
        productRepository.saveAll(nuevos);
        List<String> creados = nuevos.stream().map(Product::getCode).toList();
        int fotos = creados.isEmpty() ? 0 : fotosDeProveedor.encolar(nuevos.getFirst().getProveedor(), creados);
        return new CargaDeArticulosResponse(nuevos.size(), yaCargados, noEstan, fotos);
    }

    @Override
    @Transactional
    public void recalcularPrecios() {
        marcarPreciosActualizados();
        BigDecimal margen = margen();
        for (Product producto : productRepository.findByCostoIsNotNull()) {
            if (producto.isPrecioEditadoAMano()) {
                continue;
            }
            BigDecimal nuevo = PrecioPublicoUtil.calcular(producto.getCosto(), margen);
            if (nuevo.compareTo(PRECIO_MAXIMO) > 0) {
                throw new CampoInvalidoException("margenPorcentaje",
                        "Con ese margen el precio de " + producto.getName() + " supera el máximo permitido.");
            }
            producto.setPrice(nuevo);
        }
    }

    private void marcarPreciosActualizados() {
        businessConfigRepository.findFirstByOrderByIdAsc()
                .ifPresent(config -> config.setPreciosActualizadosEn(reloj.instant()));
    }

    private BigDecimal margen() {
        return businessConfigRepository.findFirstByOrderByIdAsc()
                .map(BusinessConfig::getMargenPorcentaje)
                .orElse(BigDecimal.ZERO);
    }

    private static String nombre(ArticuloDeProveedor articulo) {
        String descripcion = articulo.getDescripcion() == null || articulo.getDescripcion().isBlank()
                ? "Artículo sin nombre"
                : NombreDeProductoUtil.armonizar(articulo.getDescripcion());
        return descripcion.length() > LARGO_NOMBRE ? descripcion.substring(0, LARGO_NOMBRE).strip() : descripcion;
    }

    private static Specification<ArticuloDeProveedor> filtro(String buscar) {
        String texto = buscar == null ? "" : buscar.strip();
        if (texto.isEmpty()) {
            return (raiz, consulta, cb) -> cb.conjunction();
        }
        List<String> palabras = Arrays.stream(texto.split("\\s+")).filter(palabra -> !palabra.isEmpty()).toList();
        return (raiz, consulta, cb) -> {
            List<Predicate> todas = palabras.stream()
                    .map(palabra -> cb.like(raiz.get("descripcion"), "%" + escapar(palabra) + "%", '\\'))
                    .toList();
            return cb.or(
                    cb.and(todas.toArray(Predicate[]::new)),
                    cb.equal(raiz.get("codigo"), texto),
                    cb.equal(raiz.get("ean"), texto));
        };
    }

    private static String escapar(String palabra) {
        return palabra.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
