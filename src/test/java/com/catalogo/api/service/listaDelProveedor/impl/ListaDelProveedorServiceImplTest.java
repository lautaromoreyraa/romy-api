package com.catalogo.api.service.listaDelProveedor.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.dto.request.CargaDeArticulosRequest;
import java.io.InputStream;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

class ListaDelProveedorServiceImplTest {

    private static Transactional transaccionDe(Method metodo) {
        if (metodo.isAnnotationPresent(Transactional.class)) {
            return metodo.getAnnotation(Transactional.class);
        }
        return ListaDelProveedorServiceImpl.class.getAnnotation(Transactional.class);
    }

    @Test
    void subirLaListaEsUnaSolaTransaccionDeEscrituraParaQueSeaTodoONada() throws NoSuchMethodException {
        Transactional transaccion = transaccionDe(ListaDelProveedorServiceImpl.class.getMethod("subir", InputStream.class));

        assertThat(transaccion).isNotNull();
        assertThat(transaccion.readOnly()).isFalse();
    }

    @Test
    void cargarLosElegidosEsUnaSolaTransaccionDeEscrituraParaQueSeaTodoONada() throws NoSuchMethodException {
        Transactional transaccion = transaccionDe(
                ListaDelProveedorServiceImpl.class.getMethod("cargar", CargaDeArticulosRequest.class));

        assertThat(transaccion).isNotNull();
        assertThat(transaccion.readOnly()).isFalse();
    }

    @Test
    void recalcularLosPreciosEsUnaTransaccionDeEscritura() throws NoSuchMethodException {
        Transactional transaccion = transaccionDe(ListaDelProveedorServiceImpl.class.getMethod("recalcularPrecios"));

        assertThat(transaccion).isNotNull();
        assertThat(transaccion.readOnly()).isFalse();
    }
}
