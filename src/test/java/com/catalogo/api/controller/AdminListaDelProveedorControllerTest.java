package com.catalogo.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.dto.request.CargaDeArticulosRequest;
import com.catalogo.api.dto.response.ArticuloDeProveedorResponse;
import com.catalogo.api.dto.response.CargaDeArticulosResponse;
import com.catalogo.api.dto.response.ImportacionDeListaResponse;
import com.catalogo.api.dto.response.PaginaDeArticulosResponse;
import com.catalogo.api.dto.response.SubidaDeListaResponse;
import com.catalogo.api.enumeration.EstadoDeImportacion;
import com.catalogo.api.exception.ConflictException;
import com.catalogo.api.exception.InvalidReferenceException;
import com.catalogo.api.service.jwt.JwtService;
import com.catalogo.api.service.listaDelProveedor.ImportacionDeListaService;
import com.catalogo.api.service.listaDelProveedor.ListaDelProveedorService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@WebMvcTest(AdminListaDelProveedorController.class)
@AutoConfigureMockMvc(addFilters = false)
class AdminListaDelProveedorControllerTest {

    private static final String RUTA = "/api/admin/lista-del-proveedor";
    private static final Instant INICIO = Instant.parse("2026-12-01T12:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ListaDelProveedorService listaDelProveedorService;

    @MockitoBean
    private ImportacionDeListaService importacionDeListaService;

    @MockitoBean
    private JwtService jwtService;

    private static MockMultipartFile archivo(byte[] contenido) {
        return new MockMultipartFile("archivo", "lista.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", contenido);
    }

    @Test
    void sinProveedorIdRechazaLaSubidaAntesDeIniciarLaImportacion() throws Exception {
        mockMvc.perform(multipart(RUTA).file(archivo(new byte[] {1, 2, 3})))
                .andExpect(status().isBadRequest());

        org.mockito.Mockito.verifyNoInteractions(importacionDeListaService);
    }

    @Test
    void subirLaListaDevuelve202ConLaImportacionEnProceso() throws Exception {
        when(importacionDeListaService.iniciar(eq(7L), any())).thenReturn(new ImportacionDeListaResponse(
                5L, EstadoDeImportacion.EN_PROCESO, INICIO, null, null, null));

        mockMvc.perform(multipart(RUTA).file(archivo(new byte[] {1, 2, 3})).param("proveedorId", "7"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.estado").value("EN_PROCESO"))
                .andExpect(jsonPath("$.iniciadaEn").value("2026-12-01T12:00:00Z"))
                .andExpect(jsonPath("$.terminadaEn").doesNotExist())
                .andExpect(jsonPath("$.resultado").doesNotExist())
                .andExpect(jsonPath("$.error").doesNotExist());
    }

    @Test
    void subirLaListaLePasaALaImportacionElContenidoDelCampoArchivoSinProcesarloEnElPedido() throws Exception {
        byte[] contenido = {10, 20, 30, 40};
        when(importacionDeListaService.iniciar(eq(7L), any())).thenReturn(new ImportacionDeListaResponse(
                1L, EstadoDeImportacion.EN_PROCESO, INICIO, null, null, null));

        mockMvc.perform(multipart(RUTA).file(archivo(contenido)).param("proveedorId", "7"))
                .andExpect(status().isAccepted());

        ArgumentCaptor<byte[]> recibido = ArgumentCaptor.forClass(byte[].class);
        verify(importacionDeListaService).iniciar(eq(7L), recibido.capture());
        assertThat(recibido.getValue()).isEqualTo(contenido);
        verify(listaDelProveedorService, never()).subir(any(), any(), any());
    }

    @Test
    void subirLaListaMientrasOtraSeProcesaDevuelve409ConElMensajeQueLoExplica() throws Exception {
        when(importacionDeListaService.iniciar(eq(7L), any())).thenThrow(
                new ConflictException("Ya se está procesando una lista. Esperá a que termine."));

        mockMvc.perform(multipart(RUTA).file(archivo(new byte[] {1})).param("proveedorId", "7"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Ya se está procesando una lista. Esperá a que termine."));
    }

    @Test
    void laUltimaImportacionTerminadaDevuelve200ConElResumenSinFotos() throws Exception {
        when(importacionDeListaService.ultima(7L)).thenReturn(Optional.of(new ImportacionDeListaResponse(
                8L, EstadoDeImportacion.TERMINADA, INICIO, INICIO.plusSeconds(90),
                new SubidaDeListaResponse(1520, 37, 4, 2, List.of(9, 15)), null)));

        mockMvc.perform(get(RUTA + "/importaciones/ultima").param("proveedorId", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(8))
                .andExpect(jsonPath("$.estado").value("TERMINADA"))
                .andExpect(jsonPath("$.iniciadaEn").value("2026-12-01T12:00:00Z"))
                .andExpect(jsonPath("$.terminadaEn").value("2026-12-01T12:01:30Z"))
                .andExpect(jsonPath("$.resultado.articulosEnLista").value(1520))
                .andExpect(jsonPath("$.resultado.preciosActualizados").value(37))
                .andExpect(jsonPath("$.resultado.preciosSinCambios").value(4))
                .andExpect(jsonPath("$.resultado.productosFueraDeLaLista").value(2))
                .andExpect(jsonPath("$.resultado.filasInvalidas[0]").value(9))
                .andExpect(jsonPath("$.resultado.filasInvalidas[1]").value(15))
                .andExpect(jsonPath("$.resultado.fotosEnCola").doesNotExist())
                .andExpect(jsonPath("$.error").doesNotExist());
    }

    @Test
    void laUltimaImportacionFallidaDevuelve200ConElError() throws Exception {
        when(importacionDeListaService.ultima(7L)).thenReturn(Optional.of(new ImportacionDeListaResponse(
                9L, EstadoDeImportacion.FALLIDA, INICIO, INICIO.plusSeconds(5), null,
                "No se encontró la fila de títulos de la lista")));

        mockMvc.perform(get(RUTA + "/importaciones/ultima").param("proveedorId", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("FALLIDA"))
                .andExpect(jsonPath("$.resultado").doesNotExist())
                .andExpect(jsonPath("$.error").value("No se encontró la fila de títulos de la lista"));
    }

    @Test
    void sinNingunaImportacionLaUltimaDevuelve204SinCuerpo() throws Exception {
        when(importacionDeListaService.ultima(7L)).thenReturn(Optional.empty());

        MvcResult resultado = mockMvc.perform(get(RUTA + "/importaciones/ultima").param("proveedorId", "7"))
                .andExpect(status().isNoContent())
                .andReturn();

        assertThat(resultado.getResponse().getContentAsString()).isEmpty();
    }

    @Test
    void buscarSinParametrosPideLaPrimeraPaginaDeCincuentaSinFiltro() throws Exception {
        when(listaDelProveedorService.buscar(eq(7L), any(), anyInt(), anyInt()))
                .thenReturn(new PaginaDeArticulosResponse(List.of(), 0));

        mockMvc.perform(get(RUTA).param("proveedorId", "7")).andExpect(status().isOk());

        verify(listaDelProveedorService).buscar(eq(7L), argThat((String buscar) -> buscar == null || buscar.isBlank()), eq(0), eq(50));
    }

    @Test
    void buscarLePasaAlServicioLaBusquedaLaPaginaYElTamanio() throws Exception {
        when(listaDelProveedorService.buscar(eq(7L), any(), anyInt(), anyInt()))
                .thenReturn(new PaginaDeArticulosResponse(List.of(), 0));

        mockMvc.perform(get(RUTA).param("proveedorId", "7").param("buscar", "boligrafo azul").param("pagina", "3").param("tamanio", "20"))
                .andExpect(status().isOk());

        verify(listaDelProveedorService).buscar(7L, "boligrafo azul", 3, 20);
    }

    @Test
    void buscarDevuelveLosArticulosConSuPrecioPublicoYSiYaEstanCargadosMasElTotal() throws Exception {
        when(listaDelProveedorService.buscar(eq(7L), any(), anyInt(), anyInt())).thenReturn(new PaginaDeArticulosResponse(
                List.of(new ArticuloDeProveedorResponse("33754", "BOLIGRAFO PARKER", "3501179316109",
                        new BigDecimal("25155.90"), new BigDecimal("35218.00"), true)),
                1520));

        mockMvc.perform(get(RUTA).param("proveedorId", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1520))
                .andExpect(jsonPath("$.articulos[0].codigo").value("33754"))
                .andExpect(jsonPath("$.articulos[0].descripcion").value("BOLIGRAFO PARKER"))
                .andExpect(jsonPath("$.articulos[0].ean").value("3501179316109"))
                .andExpect(jsonPath("$.articulos[0].precioConIva").value(25155.90))
                .andExpect(jsonPath("$.articulos[0].precioPublico").value(35218.00))
                .andExpect(jsonPath("$.articulos[0].yaCargado").value(true));
    }

    @Test
    void buscarConTamanioCienEsValido() throws Exception {
        when(listaDelProveedorService.buscar(eq(7L), any(), anyInt(), anyInt()))
                .thenReturn(new PaginaDeArticulosResponse(List.of(), 0));

        mockMvc.perform(get(RUTA).param("proveedorId", "7").param("tamanio", "100")).andExpect(status().isOk());
    }

    @Test
    void buscarConTamanioMayorQueCienDevuelve400SinConsultar() throws Exception {
        mockMvc.perform(get(RUTA).param("proveedorId", "7").param("tamanio", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verify(listaDelProveedorService, never()).buscar(eq(7L), any(), anyInt(), anyInt());
    }

    @Test
    void cargarDevuelve200ConElResumen() throws Exception {
        when(listaDelProveedorService.cargar(any())).thenReturn(
                new CargaDeArticulosResponse(2, List.of("33756"), List.of("99999"), 2));

        mockMvc.perform(post(RUTA + "/cargar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"proveedorId": 7, "codigos": ["33754", "33755", "33756", "99999"], "categoryId": 7}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.creados").value(2))
                .andExpect(jsonPath("$.yaCargados[0]").value("33756"))
                .andExpect(jsonPath("$.noEstanEnLaLista[0]").value("99999"))
                .andExpect(jsonPath("$.fotosEnCola").value(2));

        ArgumentCaptor<CargaDeArticulosRequest> pedido = ArgumentCaptor.forClass(CargaDeArticulosRequest.class);
        verify(listaDelProveedorService).cargar(pedido.capture());
        assertThat(pedido.getValue().proveedorId()).isEqualTo(7L);
        assertThat(pedido.getValue().codigos()).containsExactly("33754", "33755", "33756", "99999");
        assertThat(pedido.getValue().categoryId()).isEqualTo(7L);
    }

    @Test
    void cargarSinCodigosDevuelve400SinCrearNada() throws Exception {
        mockMvc.perform(post(RUTA + "/cargar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"proveedorId": 7, "codigos": [], "categoryId": 7}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.codigos").exists());

        verify(listaDelProveedorService, never()).cargar(any());
    }

    @Test
    void cargarConQuinientosCodigosEsValido() throws Exception {
        when(listaDelProveedorService.cargar(any())).thenReturn(
                new CargaDeArticulosResponse(500, List.of(), List.of(), 0));

        mockMvc.perform(post(RUTA + "/cargar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoConCodigos(500)))
                .andExpect(status().isOk());
    }

    @Test
    void cargarConMasDeQuinientosCodigosDevuelve400SinCrearNada() throws Exception {
        mockMvc.perform(post(RUTA + "/cargar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoConCodigos(501)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.codigos").exists());

        verify(listaDelProveedorService, never()).cargar(any());
    }

    @Test
    void cargarSinCategoriaDevuelve400SinCrearNada() throws Exception {
        mockMvc.perform(post(RUTA + "/cargar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"proveedorId": 7, "codigos": ["33754"]}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.categoryId").exists());

        verify(listaDelProveedorService, never()).cargar(any());
    }

    @Test
    void cargarConUnaCategoriaInexistenteDevuelve400() throws Exception {
        when(listaDelProveedorService.cargar(any())).thenThrow(new InvalidReferenceException("Category not found: 999"));

        mockMvc.perform(post(RUTA + "/cargar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"proveedorId": 7, "codigos": ["33754"], "categoryId": 999}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    private static String cuerpoConCodigos(int cuantos) {
        String codigos = IntStream.range(0, cuantos)
                .mapToObj(i -> "\"" + (10000 + i) + "\"")
                .collect(Collectors.joining(","));
        return "{\"proveedorId\": 7, \"codigos\": [" + codigos + "], \"categoryId\": 7}";
    }
}
