package com.catalogo.api.repository;

import com.catalogo.api.domain.ArticuloDeProveedor;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ArticuloDeProveedorRepository
        extends JpaRepository<ArticuloDeProveedor, Long>, JpaSpecificationExecutor<ArticuloDeProveedor>,
                ArticuloDeProveedorPorLotesRepository {

    Optional<ArticuloDeProveedor> findByProveedorIdAndCodigo(Long proveedorId, String codigo);

    List<ArticuloDeProveedor> findByProveedorIdAndCodigoIn(Long proveedorId, Collection<String> codigos);
}
