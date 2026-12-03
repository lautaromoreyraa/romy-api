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
import com.catalogo.api.exception.InvalidReferenceException;
import com.catalogo.api.repository.ArticuloDeProveedorRepository;
import com.catalogo.api.repository.BusinessConfigRepository;
import com.catalogo.api.repository.CategoryRepository;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ListaDelProveedorServiceImpl implements ListaDelProveedorService {

    private static final int LARGO_NOMBRE = 150;
    private static final int LOTE = 1000;

    private final ArticuloDeProveedorRepository articuloRepository;
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final BusinessConfigRepository businessConfigRepository;
    private final FotosDeProveedorService fotosDeProveedor;
    private final JdbcTemplate jdbcTemplate;
    private final Clock reloj;

    @Override
    @Transactional
    public SubidaDeListaResponse subir(InputStream archivo) {
        LecturaDeLista lectura = ListaDelProveedorUtil.leer(archivo);
        reemplazarLista(lectura.filas());

        Map<String, BigDecimal> precios = lectura.filas().stream()
                .collect(Collectors.toMap(FilaDeLista::codigo, FilaDeLista::precioConIva));
        BigDecimal margen = margen();
        int actualizados = 0;
        int sinCambios = 0;
        int fuera = 0;
        for (Product producto : productRepository.findByCodeIsNotNull()) {
            String codigo = producto.getCode().strip();
            BigDecimal precioConIva = precios.get(codigo);
            if (precioConIva == null) {
                fuera++;
                continue;
            }
            BigDecimal nuevo = PrecioPublicoUtil.calcular(precioConIva, margen);
            if (producto.getPrice() == null || producto.getPrice().compareTo(nuevo) != 0) {
                producto.setPrice(nuevo);
                actualizados++;
            } else {
                sinCambios++;
            }
        }
        marcarPreciosActualizados();
        return new SubidaDeListaResponse(lectura.filas().size(), actualizados, sinCambios, fuera,
                lectura.filasInvalidas());
    }

    @Override
    @Transactional(readOnly = true)
    public PaginaDeArticulosResponse buscar(String buscar, int pagina, int tamanio) {
        Page<ArticuloDeProveedor> encontrados = articuloRepository.findAll(
                filtro(buscar), PageRequest.of(pagina, tamanio, Sort.by("descripcion", "codigo")));
        Set<String> cargados = productRepository.findByCodeIn(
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
        Map<String, ArticuloDeProveedor> articulos = articuloRepository.findAllById(codigos).stream()
                .collect(Collectors.toMap(ArticuloDeProveedor::getCodigo, Function.identity()));
        Set<String> cargados = productRepository.findByCodeIn(codigos).stream()
                .map(producto -> producto.getCode().strip().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());

        BigDecimal margen = margen();
        int orden = productRepository.findMaxDisplayOrderByCategoryId(categoria.getId()) + 1;
        List<String> yaCargados = new ArrayList<>();
        List<String> noEstan = new ArrayList<>();
        List<Product> nuevos = new ArrayList<>();
        for (String codigo : codigos) {
            if (cargados.contains(codigo.toLowerCase(Locale.ROOT))) {
                yaCargados.add(codigo);
                continue;
            }
            ArticuloDeProveedor articulo = articulos.get(codigo);
            if (articulo == null) {
                noEstan.add(codigo);
                continue;
            }
            nuevos.add(Product.builder()
                    .code(codigo)
                    .name(nombre(articulo))
                    .price(PrecioPublicoUtil.calcular(articulo.getPrecioConIva(), margen))
                    .category(categoria)
                    .active(true)
                    .displayOrder(orden++)
                    .build());
        }
        productRepository.saveAll(nuevos);
        List<String> creados = nuevos.stream().map(Product::getCode).toList();
        int fotos = creados.isEmpty() ? 0 : fotosDeProveedor.encolar(creados);
        return new CargaDeArticulosResponse(nuevos.size(), yaCargados, noEstan, fotos);
    }

    @Override
    @Transactional
    public void recalcularPrecios() {
        marcarPreciosActualizados();
        List<Product> conCodigo = productRepository.findByCodeIsNotNull();
        if (conCodigo.isEmpty()) {
            return;
        }
        Map<String, BigDecimal> precios = new HashMap<>();
        articuloRepository.findAllById(conCodigo.stream().map(producto -> producto.getCode().strip()).toList())
                .forEach(articulo -> precios.put(articulo.getCodigo(), articulo.getPrecioConIva()));
        BigDecimal margen = margen();
        for (Product producto : conCodigo) {
            BigDecimal precioConIva = precios.get(producto.getCode().strip());
            if (precioConIva != null) {
                producto.setPrice(PrecioPublicoUtil.calcular(precioConIva, margen));
            }
        }
    }

    private void reemplazarLista(List<FilaDeLista> filas) {
        jdbcTemplate.update("DELETE FROM articulo_de_proveedor");
        for (int desde = 0; desde < filas.size(); desde += LOTE) {
            List<Object[]> lote = filas.subList(desde, Math.min(desde + LOTE, filas.size())).stream()
                    .map(fila -> new Object[] {fila.codigo(), fila.descripcion(), fila.ean(), fila.precioConIva()})
                    .toList();
            jdbcTemplate.batchUpdate(
                    "INSERT INTO articulo_de_proveedor (codigo, descripcion, ean, precio_con_iva) VALUES (?, ?, ?, ?)",
                    lote);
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
                ? "Artículo " + articulo.getCodigo()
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
