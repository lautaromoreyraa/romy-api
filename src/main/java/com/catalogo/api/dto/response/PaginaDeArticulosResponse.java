package com.catalogo.api.dto.response;

import java.util.List;

public record PaginaDeArticulosResponse(List<ArticuloDeProveedorResponse> articulos, long total) {
}
