package com.catalogo.api.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.clearInvocations;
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
import com.catalogo.api.domain.Product;
import com.catalogo.api.domain.ProductVariant;
import com.catalogo.api.fixture.FixtureDeMysql;
import com.catalogo.api.fixture.ListaDelProveedorDePrueba;
import com.catalogo.api.fixture.ListaDelProveedorDePrueba.Formato;
import com.catalogo.api.repository.ArticuloDeProveedorRepository;
import com.catalogo.api.repository.BusinessConfigRepository;
import com.catalogo.api.repository.CategoryRepository;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.service.adminAuth.VerificacionHumanaService;
import com.catalogo.api.service.foto.FotosDeProveedorService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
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

    private static final String RUTA = "/api/admin/lista-del-proveedor";
    private static final String FOTO_A_MANO = "https://res.cloudinary.com/romy/image/upload/a-mano.jpg";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VerificacionHumanaService verificacionHumana;

    @MockitoBean
    private FotosDeProveedorService fotosDeProveedor;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ArticuloDeProveedorRepository articuloDeProveedorRepository;

    @Autowired
    private BusinessConfigRepository businessConfigRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private Category categoria;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        productRepository.deleteAll();
        articuloDeProveedorRepository.deleteAll();
        margen("40");
        categoria = categoryRepository.save(Category.builder()
                .name("Lista del proveedor " + System.nanoTime())
                .displayOrder(0)
                .active(true)
                .build());
        when(fotosDeProveedor.encolar(any())).thenAnswer(invocation -> ((Collection<?>) invocation.getArgument(0)).size());
        token = obtenerToken();
    }

    @Test
    void subirActualizaElPrecioPublicoDeLosProductosDeLaListaYDevuelveElResumen() throws Exception {
        Product boligrafo = guardar("Bolígrafo", "33754", "1000.00", null);
        Product lapiz = guardar("Lápiz", "33755", "14000.00", FOTO_A_MANO);
        Product ajeno = guardar("Ajeno", "88888", "500.00", null);

        subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "**BOLIGRAFO PARKER", "3501179316109", "$ 25.155,90")
                .articulo(33755, "LAPIZ", "3501179316110", 10000.00)
                .articulo("50000", "GOMA", "3501179316111", "$ 300,00")
                .articulo("ABC", "CODIGO RARO", "3501179316112", "$ 300,00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.articulosEnLista").value(3))
                .andExpect(jsonPath("$.preciosActualizados").value(1))
                .andExpect(jsonPath("$.preciosSinCambios").value(1))
                .andExpect(jsonPath("$.productosFueraDeLaLista").value(1))
                .andExpect(jsonPath("$.filasInvalidas.length()").value(1))
                .andExpect(jsonPath("$.filasInvalidas[0]").value(11))
                .andExpect(jsonPath("$.fotosEnCola").value(1));

        assertThat(precioDe(boligrafo)).isEqualByComparingTo("35218.00");
        assertThat(precioDe(lapiz)).isEqualByComparingTo("14000.00");
        assertThat(precioDe(ajeno)).isEqualByComparingTo("500.00");
    }

    @Test
    void subirNoTocaLasVariantesNiLosProductosSinCodigo() throws Exception {
        Product boligrafo = guardar("Bolígrafo", "33754", "1000.00", null);
        Product sinCodigo = guardar("Sin código", null, "100.00", null);

        subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "BOLIGRAFO", "3501179316109", "$ 1.000,00"))
                .andExpect(status().isOk());

        Product recargado = productRepository.findByIdWithVariants(boligrafo.getId()).orElseThrow();
        assertThat(recargado.getPrice()).isEqualByComparingTo("1400.00");
        assertThat(recargado.getVariants()).hasSize(1);
        assertThat(recargado.getVariants().getFirst().getPrice()).isEqualByComparingTo("800.00");
        assertThat(precioDe(sinCodigo)).isEqualByComparingTo("100.00");
    }

    @ParameterizedTest
    @EnumSource(Formato.class)
    void subirGuardaCadaArticuloDeLaListaConSusDatos(Formato formato) throws Exception {
        subir(ListaDelProveedorDePrueba.delProveedor(formato)
                .articulo(33754, "**BOLIGRAFO PARKER URBAN PERLA RB F.BLK GB", 3501179316109L, "$ 25.155,90"))
                .andExpect(status().isOk());

        ArticuloDeProveedor articulo = articuloDeProveedorRepository.findById("33754").orElseThrow();
        assertThat(articulo.getDescripcion()).isEqualTo("BOLIGRAFO PARKER URBAN PERLA RB F.BLK GB");
        assertThat(articulo.getEan()).isEqualTo("3501179316109");
        assertThat(articulo.getPrecioConIva()).isEqualByComparingTo("25155.90");
    }

    @Test
    void subirReemplazaLaListaGuardadaPorLaNueva() throws Exception {
        subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("10001", "VIEJO", "1", "$ 100,00")
                .articulo("10002", "SIGUE", "2", "$ 200,00"))
                .andExpect(status().isOk());

        subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("10002", "SIGUE CON OTRO PRECIO", "2", "$ 250,00")
                .articulo("10003", "NUEVO", "3", "$ 300,00"))
                .andExpect(status().isOk());

        assertThat(articuloDeProveedorRepository.findAll())
                .extracting(ArticuloDeProveedor::getCodigo)
                .containsExactlyInAnyOrder("10002", "10003");
        ArticuloDeProveedor sigue = articuloDeProveedorRepository.findById("10002").orElseThrow();
        assertThat(sigue.getDescripcion()).isEqualTo("SIGUE CON OTRO PRECIO");
        assertThat(sigue.getPrecioConIva()).isEqualByComparingTo("250.00");
    }

    @Test
    void subirEncolaLasFotosDeLosProductosDeLaListaSinFotoAunqueSuPrecioNoCambie() throws Exception {
        guardar("Lápiz sin foto", "33755", "14000.00", null);
        guardar("Bolígrafo con foto", "33754", "1000.00", FOTO_A_MANO);
        guardar("Ajeno sin foto", "88888", "500.00", null);

        subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "BOLIGRAFO", "1", "$ 25.155,90")
                .articulo("33755", "LAPIZ", "2", "$ 10.000,00")
                .articulo("50000", "GOMA", "3", "$ 300,00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fotosEnCola").value(1));

        assertThat(codigosEncolados()).containsExactly("33755");
    }

    @Test
    void unaListaSinFilaDeTitulosDevuelve400YNoCambiaNada() throws Exception {
        Product boligrafo = guardar("Bolígrafo", "33754", "1000.00", null);
        subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "BOLIGRAFO", "1", "$ 25.155,90"))
                .andExpect(status().isOk());

        subir(ListaDelProveedorDePrueba.vacia(Formato.XLSX)
                .fila("Código", "Descripcion", "Precio")
                .fila("33754", "BOLIGRAFO OTRO", "$ 99.999,00")
                .fila("40000", "NUEVO", "$ 10,00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").isNotEmpty());

        assertThat(articuloDeProveedorRepository.findAll())
                .extracting(ArticuloDeProveedor::getCodigo)
                .containsExactly("33754");
        assertThat(articuloDeProveedorRepository.findById("33754").orElseThrow().getPrecioConIva())
                .isEqualByComparingTo("25155.90");
        assertThat(precioDe(boligrafo)).isEqualByComparingTo("35218.00");
    }

    @Test
    void unaListaSinNingunaFilaValidaDevuelve400YNoCambiaNada() throws Exception {
        Product boligrafo = guardar("Bolígrafo", "33754", "1000.00", null);
        subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "BOLIGRAFO", "1", "$ 25.155,90"))
                .andExpect(status().isOk());
        clearInvocations(fotosDeProveedor);

        subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("ABC", "CODIGO RARO", "1", "$ 100,00")
                .articulo("33754", "SIN PRECIO", "2", "consultar"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());

        assertThat(articuloDeProveedorRepository.findAll())
                .extracting(ArticuloDeProveedor::getCodigo)
                .containsExactly("33754");
        assertThat(precioDe(boligrafo)).isEqualByComparingTo("35218.00");
        assertThat(codigosEncolados()).isEmpty();
    }

    @Test
    void unArchivoQueNoEsUnExcelDevuelve400() throws Exception {
        mockMvc.perform(multipart(RUTA)
                        .file(new MockMultipartFile("archivo", "lista.csv", "text/csv",
                                "Código,Precio c/ IVA\n33754,100\n".getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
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
        assertThat(azul.get("codigo").asText()).isEqualTo("10001");
        assertThat(azul.get("descripcion").asText()).isEqualTo("BOLIGRAFO BIC AZUL");
        assertThat(azul.get("ean").asText()).isEqualTo("7790000000011");
        assertThat(azul.get("precioConIva").decimalValue()).isEqualByComparingTo("1000.00");
        assertThat(azul.get("precioPublico").decimalValue()).isEqualByComparingTo("1400.00");
        assertThat(azul.get("yaCargado").asBoolean()).isFalse();
        JsonNode rojo = pagina.get("articulos").get(1);
        assertThat(rojo.get("codigo").asText()).isEqualTo("10002");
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
                productRepository.findByCodeIgnoreCase("10001").orElseThrow().getId()).orElseThrow();
        assertThat(creado.getCode()).isEqualTo("10001");
        assertThat(creado.getName()).isEqualTo("BOLIGRAFO BIC AZUL");
        assertThat(creado.getPrice()).isEqualByComparingTo("1400.00");
        assertThat(creado.getCategory().getId()).isEqualTo(categoria.getId());
        assertThat(creado.isActive()).isTrue();
        assertThat(creado.getDescription()).isNull();
        assertThat(creado.getVariants()).isEmpty();
        assertThat(productRepository.findByCodeIgnoreCase("10003").orElseThrow().getName())
                .isEqualTo("CUADERNO ÉXITO AZUL");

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

        mockMvc.perform(put("/api/admin/business-config")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoDeConfiguracion("50")))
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

    private void subirListaParaBuscar() throws Exception {
        subir(ListaDelProveedorDePrueba.delProveedor()
                .articulo("10003", "CUADERNO ÉXITO AZUL", "7790000000035", "$ 2.000,00")
                .articulo("10001", "**BOLIGRAFO BIC AZUL", "7790000000011", "$ 1.000,00")
                .articulo("10005", "LAPIZ NEGRO", "7790000000059", "$ 300,00")
                .articulo("10002", "BOLIGRAFO BIC ROJO", "7790000000028", "$ 1.000,00")
                .articulo("10004", "ADHESIVO VINILICO", "7790000000042", "$ 500,00"))
                .andExpect(status().isOk());
    }

    private ResultActions subir(ListaDelProveedorDePrueba lista) throws Exception {
        return mockMvc.perform(multipart(RUTA)
                .file(new MockMultipartFile("archivo", "lista.xlsx",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", lista.bytes()))
                .header("Authorization", "Bearer " + token));
    }

    private JsonNode buscar(String texto, int pagina, int tamanio) throws Exception {
        MvcResult resultado = mockMvc.perform(get(RUTA)
                        .header("Authorization", "Bearer " + token)
                        .param("buscar", texto)
                        .param("pagina", String.valueOf(pagina))
                        .param("tamanio", String.valueOf(tamanio)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(resultado.getResponse().getContentAsString());
    }

    private ResultActions cargar(List<String> codigos, Long categoryId) throws Exception {
        String cuerpo = objectMapper.writeValueAsString(new CuerpoDeCarga(codigos, categoryId));
        return mockMvc.perform(post(RUTA + "/cargar")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    private record CuerpoDeCarga(List<String> codigos, Long categoryId) {
    }

    private static List<String> codigos(JsonNode pagina) {
        List<String> codigos = new ArrayList<>();
        pagina.get("articulos").forEach(articulo -> codigos.add(articulo.get("codigo").asText()));
        return codigos;
    }

    private static List<String> descripciones(JsonNode pagina) {
        List<String> descripciones = new ArrayList<>();
        pagina.get("articulos").forEach(articulo -> descripciones.add(articulo.get("descripcion").asText()));
        return descripciones;
    }

    @SuppressWarnings("unchecked")
    private List<String> codigosEncolados() {
        ArgumentCaptor<Collection<String>> encolados = ArgumentCaptor.forClass(Collection.class);
        verify(fotosDeProveedor, atLeast(0)).encolar(encolados.capture());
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

    private static String cuerpoDeConfiguracion(String margen) {
        return """
                {
                  "name": "Librería Romy",
                  "logoUrl": null,
                  "whatsappNumber": "5493624123456",
                  "currency": "ARS",
                  "margenPorcentaje": %s
                }""".formatted(margen);
    }

    private Product guardar(String nombre, String codigo, String precio, String imagen) {
        Product producto = Product.builder()
                .category(categoria)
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

        return objectMapper.readTree(login.getResponse().getContentAsString()).get("token").asText();
    }
}
