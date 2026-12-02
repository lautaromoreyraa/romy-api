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
import com.catalogo.api.dto.response.PaginaDeArticulosResponse;
import com.catalogo.api.dto.response.SubidaDeListaResponse;
import com.catalogo.api.exception.InvalidReferenceException;
import com.catalogo.api.exception.ListaDelProveedorInvalidaException;
import com.catalogo.api.service.jwt.JwtService;
import com.catalogo.api.service.listaDelProveedor.ListaDelProveedorService;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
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

@WebMvcTest(AdminListaDelProveedorController.class)
@AutoConfigureMockMvc(addFilters = false)
class AdminListaDelProveedorControllerTest {

    private static final String RUTA = "/api/admin/lista-del-proveedor";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ListaDelProveedorService listaDelProveedorService;

    @MockitoBean
    private JwtService jwtService;

    private static MockMultipartFile archivo(byte[] contenido) {
        return new MockMultipartFile("archivo", "lista.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", contenido);
    }

    @Test
    void subirLaListaDevuelve200ConElResumen() throws Exception {
        when(listaDelProveedorService.subir(any())).thenReturn(
                new SubidaDeListaResponse(1520, 37, 4, 2, List.of(9, 15), 12));

        mockMvc.perform(multipart(RUTA).file(archivo(new byte[] {1, 2, 3})))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.articulosEnLista").value(1520))
                .andExpect(jsonPath("$.preciosActualizados").value(37))
                .andExpect(jsonPath("$.preciosSinCambios").value(4))
                .andExpect(jsonPath("$.productosFueraDeLaLista").value(2))
                .andExpect(jsonPath("$.filasInvalidas[0]").value(9))
                .andExpect(jsonPath("$.filasInvalidas[1]").value(15))
                .andExpect(jsonPath("$.fotosEnCola").value(12));
    }

    @Test
    void subirLaListaLePasaAlServicioElContenidoDelCampoArchivo() throws Exception {
        byte[] contenido = {10, 20, 30, 40};
        AtomicReference<byte[]> recibido = new AtomicReference<>();
        when(listaDelProveedorService.subir(any())).thenAnswer(invocation -> {
            recibido.set(((InputStream) invocation.getArgument(0)).readAllBytes());
            return new SubidaDeListaResponse(1, 0, 0, 0, List.of(), 0);
        });

        mockMvc.perform(multipart(RUTA).file(archivo(contenido)))
                .andExpect(status().isOk());

        assertThat(recibido.get()).isEqualTo(contenido);
    }

    @Test
    void unaListaInvalidaDevuelve400ConElMensajeQueLoExplica() throws Exception {
        when(listaDelProveedorService.subir(any())).thenThrow(
                new ListaDelProveedorInvalidaException("No se encontró la fila de títulos de la lista"));

        mockMvc.perform(multipart(RUTA).file(archivo(new byte[] {1})))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("No se encontró la fila de títulos de la lista"));
    }

    @Test
    void buscarSinParametrosPideLaPrimeraPaginaDeCincuentaSinFiltro() throws Exception {
        when(listaDelProveedorService.buscar(any(), anyInt(), anyInt()))
                .thenReturn(new PaginaDeArticulosResponse(List.of(), 0));

        mockMvc.perform(get(RUTA)).andExpect(status().isOk());

        verify(listaDelProveedorService).buscar(argThat(buscar -> buscar == null || buscar.isBlank()), eq(0), eq(50));
    }

    @Test
    void buscarLePasaAlServicioLaBusquedaLaPaginaYElTamanio() throws Exception {
        when(listaDelProveedorService.buscar(any(), anyInt(), anyInt()))
                .thenReturn(new PaginaDeArticulosResponse(List.of(), 0));

        mockMvc.perform(get(RUTA).param("buscar", "boligrafo azul").param("pagina", "3").param("tamanio", "20"))
                .andExpect(status().isOk());

        verify(listaDelProveedorService).buscar("boligrafo azul", 3, 20);
    }

    @Test
    void buscarDevuelveLosArticulosConSuPrecioPublicoYSiYaEstanCargadosMasElTotal() throws Exception {
        when(listaDelProveedorService.buscar(any(), anyInt(), anyInt())).thenReturn(new PaginaDeArticulosResponse(
                List.of(new ArticuloDeProveedorResponse("33754", "BOLIGRAFO PARKER", "3501179316109",
                        new BigDecimal("25155.90"), new BigDecimal("35218.00"), true)),
                1520));

        mockMvc.perform(get(RUTA))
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
        when(listaDelProveedorService.buscar(any(), anyInt(), anyInt()))
                .thenReturn(new PaginaDeArticulosResponse(List.of(), 0));

        mockMvc.perform(get(RUTA).param("tamanio", "100")).andExpect(status().isOk());
    }

    @Test
    void buscarConTamanioMayorQueCienDevuelve400SinConsultar() throws Exception {
        mockMvc.perform(get(RUTA).param("tamanio", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verify(listaDelProveedorService, never()).buscar(any(), anyInt(), anyInt());
    }

    @Test
    void cargarDevuelve200ConElResumen() throws Exception {
        when(listaDelProveedorService.cargar(any())).thenReturn(
                new CargaDeArticulosResponse(2, List.of("33756"), List.of("99999"), 2));

        mockMvc.perform(post(RUTA + "/cargar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigos": ["33754", "33755", "33756", "99999"], "categoryId": 7}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.creados").value(2))
                .andExpect(jsonPath("$.yaCargados[0]").value("33756"))
                .andExpect(jsonPath("$.noEstanEnLaLista[0]").value("99999"))
                .andExpect(jsonPath("$.fotosEnCola").value(2));

        ArgumentCaptor<CargaDeArticulosRequest> pedido = ArgumentCaptor.forClass(CargaDeArticulosRequest.class);
        verify(listaDelProveedorService).cargar(pedido.capture());
        assertThat(pedido.getValue().codigos()).containsExactly("33754", "33755", "33756", "99999");
        assertThat(pedido.getValue().categoryId()).isEqualTo(7L);
    }

    @Test
    void cargarSinCodigosDevuelve400SinCrearNada() throws Exception {
        mockMvc.perform(post(RUTA + "/cargar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigos": [], "categoryId": 7}"""))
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
                                {"codigos": ["33754"]}"""))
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
                                {"codigos": ["33754"], "categoryId": 999}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    private static String cuerpoConCodigos(int cuantos) {
        String codigos = IntStream.range(0, cuantos)
                .mapToObj(i -> "\"" + (10000 + i) + "\"")
                .collect(Collectors.joining(","));
        return "{\"codigos\": [" + codigos + "], \"categoryId\": 7}";
    }
}
