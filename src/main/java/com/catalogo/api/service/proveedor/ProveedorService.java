package com.catalogo.api.service.proveedor;

import com.catalogo.api.dto.request.ProveedorRequest;
import com.catalogo.api.dto.response.ProveedorResponse;
import java.util.List;

public interface ProveedorService {

    List<ProveedorResponse> listar();

    ProveedorResponse crear(ProveedorRequest request);

    ProveedorResponse editar(Long id, ProveedorRequest request);
}
