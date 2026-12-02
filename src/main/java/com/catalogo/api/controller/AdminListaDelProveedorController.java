package com.catalogo.api.controller;

import com.catalogo.api.dto.request.CargaDeArticulosRequest;
import com.catalogo.api.dto.response.CargaDeArticulosResponse;
import com.catalogo.api.dto.response.PaginaDeArticulosResponse;
import com.catalogo.api.dto.response.SubidaDeListaResponse;
import com.catalogo.api.service.listaDelProveedor.ListaDelProveedorService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.io.IOException;
import java.io.InputStream;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/admin/lista-del-proveedor")
@RequiredArgsConstructor
public class AdminListaDelProveedorController {

    private final ListaDelProveedorService listaDelProveedorService;

    @PostMapping(consumes = "multipart/form-data")
    public SubidaDeListaResponse subir(@RequestPart("archivo") MultipartFile archivo) throws IOException {
        try (InputStream contenido = archivo.getInputStream()) {
            return listaDelProveedorService.subir(contenido);
        }
    }

    @GetMapping
    public PaginaDeArticulosResponse buscar(
            @RequestParam(required = false) String buscar,
            @RequestParam(defaultValue = "0") @Min(0) int pagina,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int tamanio) {
        return listaDelProveedorService.buscar(buscar, pagina, tamanio);
    }

    @PostMapping("/cargar")
    public CargaDeArticulosResponse cargar(@Valid @RequestBody CargaDeArticulosRequest request) {
        return listaDelProveedorService.cargar(request);
    }
}
