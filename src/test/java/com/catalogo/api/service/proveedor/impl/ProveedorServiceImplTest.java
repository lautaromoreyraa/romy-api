package com.catalogo.api.service.proveedor.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.catalogo.api.domain.Proveedor;
import com.catalogo.api.dto.request.ProveedorRequest;
import com.catalogo.api.dto.response.ProveedorResponse;
import com.catalogo.api.exception.ConflictException;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.mapper.proveedor.impl.ProveedorMapperImpl;
import com.catalogo.api.repository.ProveedorRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ProveedorServiceImplTest {

    private final ProveedorRepository proveedores = mock(ProveedorRepository.class);
    private final ProveedorServiceImpl servicio = new ProveedorServiceImpl(proveedores, new ProveedorMapperImpl());

    @Test
    void creaSinUrlsAunqueYaExistanMuchosProveedores() {
        when(proveedores.count()).thenReturn(1000L);
        when(proveedores.save(any(Proveedor.class))).thenAnswer(invocacion -> {
            Proveedor nuevo = invocacion.getArgument(0);
            nuevo.setId(1001L);
            return nuevo;
        });

        assertThat(servicio.crear(new ProveedorRequest("Sur", null, null)))
                .isEqualTo(new ProveedorResponse(1001L, "Sur", null, null));
    }

    @Test
    void rechazaElNombreRepetidoSinDistinguirMayusculas() {
        when(proveedores.existsByNombreIgnoreCase("SUR")).thenReturn(true);

        assertThatThrownBy(() -> servicio.crear(new ProveedorRequest("SUR", null, null)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void editarUnProveedorInexistenteInformaQueNoSeEncontro() {
        when(proveedores.findById(22L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.editar(22L, new ProveedorRequest("Sur", null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
