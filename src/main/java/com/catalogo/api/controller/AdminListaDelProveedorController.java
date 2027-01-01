package com.catalogo.api.controller;

import com.catalogo.api.dto.request.CargaDeArticulosRequest;
import com.catalogo.api.dto.response.CargaDeArticulosResponse;
import com.catalogo.api.dto.response.ImportacionDeListaResponse;
import com.catalogo.api.dto.response.PaginaDeArticulosResponse;
import com.catalogo.api.service.listaDelProveedor.ImportacionDeListaService;
import com.catalogo.api.service.listaDelProveedor.ListaDelProveedorService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
    private final ImportacionDeListaService importacionDeListaService;

    @PostMapping(consumes = "multipart/form-data")
    public ResponseEntity<ImportacionDeListaResponse> subir(
            @RequestParam Long proveedorId, @RequestPart("archivo") MultipartFile archivo) throws IOException {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(importacionDeListaService.iniciar(proveedorId, archivo.getBytes()));
    }

    @GetMapping("/importaciones/ultima")
    public ResponseEntity<ImportacionDeListaResponse> ultimaImportacion(@RequestParam Long proveedorId) {
        return importacionDeListaService.ultima(proveedorId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping
    public PaginaDeArticulosResponse buscar(
            @RequestParam Long proveedorId,
            @RequestParam(required = false) String buscar,
            @RequestParam(defaultValue = "0") @Min(0) int pagina,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int tamanio) {
        return listaDelProveedorService.buscar(proveedorId, buscar, pagina, tamanio);
    }

    @PostMapping("/cargar")
    public CargaDeArticulosResponse cargar(@Valid @RequestBody CargaDeArticulosRequest request) {
        return listaDelProveedorService.cargar(request);
    }
}
