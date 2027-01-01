package com.catalogo.api.mapper.proveedor;

import com.catalogo.api.domain.Proveedor;
import com.catalogo.api.dto.response.ProveedorResponse;

public interface ProveedorMapper {

    ProveedorResponse toResponse(Proveedor proveedor);
}
