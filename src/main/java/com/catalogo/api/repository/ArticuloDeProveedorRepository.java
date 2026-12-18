package com.catalogo.api.repository;

import com.catalogo.api.domain.ArticuloDeProveedor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ArticuloDeProveedorRepository
        extends JpaRepository<ArticuloDeProveedor, String>, JpaSpecificationExecutor<ArticuloDeProveedor>, ArticuloDeProveedorLotesRepository {
}
