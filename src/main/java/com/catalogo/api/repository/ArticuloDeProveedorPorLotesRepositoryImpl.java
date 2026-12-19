package com.catalogo.api.repository;

import com.catalogo.api.util.FilaDeLista;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;

@RequiredArgsConstructor
public class ArticuloDeProveedorPorLotesRepositoryImpl implements ArticuloDeProveedorPorLotesRepository {

    private static final int LOTE = 1000;

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void reemplazarLista(Long proveedorId, List<FilaDeLista> filas) {
        jdbcTemplate.update("DELETE FROM articulo_de_proveedor WHERE proveedor_id = ?", proveedorId);
        for (int desde = 0; desde < filas.size(); desde += LOTE) {
            List<Object[]> lote = filas.subList(desde, Math.min(desde + LOTE, filas.size())).stream()
                    .map(fila -> new Object[] {proveedorId, fila.codigo(), fila.descripcion(), fila.ean(), fila.precioConIva()})
                    .toList();
            jdbcTemplate.batchUpdate(
                    "INSERT INTO articulo_de_proveedor (proveedor_id, codigo, descripcion, ean, precio_con_iva) VALUES (?, ?, ?, ?, ?)",
                    lote);
        }
    }
}
