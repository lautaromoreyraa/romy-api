package com.catalogo.api.repository;

import com.catalogo.api.domain.BusinessConfig;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BusinessConfigRepository extends JpaRepository<BusinessConfig, Long> {

    /**
     * A deployment holds a single business config row. This fetches it
     * without the caller needing to know (or guess) its id.
     */
    Optional<BusinessConfig> findFirstByOrderByIdAsc();
}
