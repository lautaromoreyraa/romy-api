package com.catalogo.api.repository;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

public interface BloqueoDeImportacionDeListaRepository {

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    boolean estaBloqueada(Long id);
}
