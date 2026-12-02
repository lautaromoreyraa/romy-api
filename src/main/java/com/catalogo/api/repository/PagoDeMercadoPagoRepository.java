package com.catalogo.api.repository;

import com.catalogo.api.domain.PagoDeMercadoPago;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PagoDeMercadoPagoRepository extends JpaRepository<PagoDeMercadoPago, Long> {

    boolean existsByPagoId(String pagoId);
}
