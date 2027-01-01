package com.catalogo.api.service.proveedor.impl;

import com.catalogo.api.domain.Proveedor;
import com.catalogo.api.dto.request.ProveedorRequest;
import com.catalogo.api.dto.response.ProveedorResponse;
import com.catalogo.api.exception.ConflictException;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.mapper.proveedor.ProveedorMapper;
import com.catalogo.api.repository.ProveedorRepository;
import com.catalogo.api.service.proveedor.ProveedorService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class ProveedorServiceImpl implements ProveedorService {

    private final ProveedorRepository proveedores;
    private final ProveedorMapper mapper;

    @Override
    @Transactional(readOnly = true)
    public List<ProveedorResponse> listar() {
        return proveedores.findAllByOrderByNombreAsc().stream().map(mapper::toResponse).toList();
    }

    @Override
    public ProveedorResponse crear(ProveedorRequest request) {
        return guardar(new Proveedor(), request);
    }

    @Override
    public ProveedorResponse editar(Long id, ProveedorRequest request) {
        Proveedor proveedor = proveedores.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Proveedor inexistente: " + id));
        return guardar(proveedor, request);
    }

    private ProveedorResponse guardar(Proveedor proveedor, ProveedorRequest request) {
        String nombre = request.nombre().strip();
        if (!nombre.equalsIgnoreCase(proveedor.getNombre()) && proveedores.existsByNombreIgnoreCase(nombre)) {
            throw new ConflictException("Ya existe un proveedor con ese nombre");
        }
        proveedor.setNombre(nombre);
        proveedor.setUrlDePlanilla(request.urlDePlanilla());
        proveedor.setUrlDeFotos(request.urlDeFotos());
        return mapper.toResponse(proveedores.save(proveedor));
    }
}
