package com.catalogo.api.service.foto;

import com.catalogo.api.domain.Proveedor;
import java.util.Collection;

public interface FotosDeProveedorService {

    int encolar(Proveedor proveedor, Collection<String> codigos);
}
