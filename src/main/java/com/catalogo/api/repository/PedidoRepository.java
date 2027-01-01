package com.catalogo.api.repository;

import com.catalogo.api.domain.Pedido;
import com.catalogo.api.enumeration.EstadoDePedido;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PedidoRepository extends JpaRepository<Pedido, Long> {

    int TOPE_DEL_LISTADO = 200;

    @Query("""
            SELECT DISTINCT p FROM Pedido p
            LEFT JOIN FETCH p.lineas
            WHERE p.numero = :numero
            """)
    Optional<Pedido> findConLineas(@Param("numero") Long numero);

    @Query("""
            SELECT DISTINCT p FROM Pedido p
            LEFT JOIN FETCH p.lineas
            WHERE p.idPublico = :idPublico
            """)
    Optional<Pedido> findConLineasPorIdPublico(@Param("idPublico") String idPublico);

    @Query("""
            SELECT p FROM Pedido p
            WHERE (:estado IS NULL OR p.estado = :estado)
            ORDER BY CASE WHEN p.estado IN (com.catalogo.api.enumeration.EstadoDePedido.NUEVO,
                                          com.catalogo.api.enumeration.EstadoDePedido.PAGADO) THEN 0 ELSE 1 END,
                     p.numero DESC
            """)
    List<Pedido> listar(@Param("estado") EstadoDePedido estado, Pageable pagina);

    default List<Pedido> listar(EstadoDePedido estado) {
        return listar(estado, PageRequest.of(0, TOPE_DEL_LISTADO));
    }

    List<Pedido> findByEstadoAndVenceEnLessThanEqual(EstadoDePedido estado, Instant limite);
}
