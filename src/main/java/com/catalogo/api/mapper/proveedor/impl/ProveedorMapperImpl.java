package com.catalogo.api.mapper.proveedor.impl;

import com.catalogo.api.domain.Proveedor;
import com.catalogo.api.dto.response.ProveedorResponse;
import com.catalogo.api.mapper.proveedor.ProveedorMapper;
import org.springframework.stereotype.Component;

@Component
public class ProveedorMapperImpl implements ProveedorMapper {

    @Override
    public ProveedorResponse toResponse(Proveedor proveedor) {
        return new ProveedorResponse(proveedor.getId(), proveedor.getNombre(),
                proveedor.getUrlDePlanilla(), proveedor.getUrlDeFotos());
    }
}
