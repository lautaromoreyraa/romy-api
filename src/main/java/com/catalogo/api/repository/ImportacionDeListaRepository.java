package com.catalogo.api.repository;

import com.catalogo.api.domain.ImportacionDeLista;
import com.catalogo.api.enumeration.EstadoDeImportacion;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportacionDeListaRepository extends JpaRepository<ImportacionDeLista, Long> {

    Optional<ImportacionDeLista> findFirstByOrderByIdDesc();

    boolean existsByEstado(EstadoDeImportacion estado);
}
