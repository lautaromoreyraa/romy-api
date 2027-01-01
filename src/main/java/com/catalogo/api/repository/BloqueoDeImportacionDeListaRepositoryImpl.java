package com.catalogo.api.repository;

import java.sql.SQLException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

@RequiredArgsConstructor
public class BloqueoDeImportacionDeListaRepositoryImpl implements BloqueoDeImportacionDeListaRepository {

    private static final int ERROR_LOCK_NOWAIT = 3572;
    private static final int ERROR_LOCK_WAIT_TIMEOUT = 1205;

    private final JdbcTemplate jdbcTemplate;

    @Override
    public boolean estaBloqueada(Long id) {
        try {
            jdbcTemplate.queryForList("SELECT id FROM importacion_de_lista WHERE id = ? FOR UPDATE NOWAIT", Long.class, id);
            return false;
        } catch (PessimisticLockingFailureException e) {
            return true;
        } catch (DataAccessException e) {
            if (esBloqueoDeFila(e)) {
                return true;
            }
            throw e;
        }
    }

    private static boolean esBloqueoDeFila(Throwable error) {
        Throwable actual = error;
        while (actual != null) {
            if (actual instanceof SQLException sql
                    && (sql.getErrorCode() == ERROR_LOCK_NOWAIT || sql.getErrorCode() == ERROR_LOCK_WAIT_TIMEOUT)) {
                return true;
            }
            actual = actual.getCause();
        }
        return false;
    }
}
