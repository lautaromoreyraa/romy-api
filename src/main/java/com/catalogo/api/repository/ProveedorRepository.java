package com.catalogo.api.repository;

import com.catalogo.api.domain.Proveedor;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProveedorRepository extends JpaRepository<Proveedor, Long> {

    List<Proveedor> findAllByOrderByNombreAsc();

    boolean existsByNombreIgnoreCase(String nombre);
}
