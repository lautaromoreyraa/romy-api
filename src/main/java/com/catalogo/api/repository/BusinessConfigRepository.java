package com.catalogo.api.repository;

import com.catalogo.api.domain.BusinessConfig;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BusinessConfigRepository extends JpaRepository<BusinessConfig, Long> {

    Optional<BusinessConfig> findFirstByOrderByIdAsc();
}
