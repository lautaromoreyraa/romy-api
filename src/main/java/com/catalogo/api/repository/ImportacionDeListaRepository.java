package com.catalogo.api.repository;

import com.catalogo.api.domain.ImportacionDeLista;
import com.catalogo.api.enumeration.EstadoDeImportacion;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ImportacionDeListaRepository
        extends JpaRepository<ImportacionDeLista, Long>, BloqueoDeImportacionDeListaRepository {

    Optional<ImportacionDeLista> findFirstByProveedorIdOrderByIdDesc(Long proveedorId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from ImportacionDeLista i where i.id = :id")
    Optional<ImportacionDeLista> buscarBloqueada(@Param("id") Long id);

    boolean existsByEstado(EstadoDeImportacion estado);
}
