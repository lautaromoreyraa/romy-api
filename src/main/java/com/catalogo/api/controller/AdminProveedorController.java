package com.catalogo.api.controller;

import com.catalogo.api.dto.request.ProveedorRequest;
import com.catalogo.api.dto.response.ProveedorResponse;
import com.catalogo.api.service.proveedor.ProveedorService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/proveedores")
@RequiredArgsConstructor
public class AdminProveedorController {

    private final ProveedorService servicio;

    @GetMapping
    public List<ProveedorResponse> listar() {
        return servicio.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProveedorResponse crear(@Valid @RequestBody ProveedorRequest request) {
        return servicio.crear(request);
    }

    @PutMapping("/{id}")
    public ProveedorResponse editar(@PathVariable Long id, @Valid @RequestBody ProveedorRequest request) {
        return servicio.editar(id, request);
    }
}
