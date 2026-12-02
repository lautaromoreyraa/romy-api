package com.catalogo.api.service.businessConfig.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.catalogo.api.dto.request.BusinessConfigUpdateRequest;
import com.catalogo.api.dto.response.AdminBusinessConfigResponse;
import com.catalogo.api.dto.response.BusinessConfigResponse;
import com.catalogo.api.domain.BusinessConfig;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.mapper.businessConfig.impl.BusinessConfigMapperImpl;
import com.catalogo.api.repository.BusinessConfigRepository;
import com.catalogo.api.service.listaDelProveedor.ListaDelProveedorService;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BusinessConfigServiceImplTest {

    @Mock
    private BusinessConfigRepository businessConfigRepository;

    @Mock
    private ListaDelProveedorService listaDelProveedorService;

    private BusinessConfigServiceImpl businessConfigService;

    @BeforeEach
    void setUp() {
        businessConfigService = new BusinessConfigServiceImpl(
                businessConfigRepository, new BusinessConfigMapperImpl(), listaDelProveedorService);
    }

    private static BusinessConfig configConMargen(String margen) {
        return BusinessConfig.builder()
                .id(1L)
                .name("Tano")
                .logoUrl("https://res.cloudinary.com/demo/tano-logo.png")
                .whatsappNumber("5493624123456")
                .currency("ARS")
                .margenPorcentaje(new BigDecimal(margen))
                .build();
    }

    private static BusinessConfigUpdateRequest pedidoConMargen(String margen) {
        return new BusinessConfigUpdateRequest(
                "Tano", "https://res.cloudinary.com/demo/tano-logo.png", "5493624123456", "ARS", new BigDecimal(margen));
    }

    @Test
    void getConfig_returnsMappedResponse_whenConfigExists() {
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(configConMargen("40")));

        BusinessConfigResponse response = businessConfigService.getConfig();

        assertThat(response.name()).isEqualTo("Tano");
        assertThat(response.whatsappNumber()).isEqualTo("5493624123456");
        assertThat(response.currency()).isEqualTo("ARS");
    }

    @Test
    void getConfig_throwsResourceNotFound_whenNoConfigExists() {
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.empty());

        assertThatThrownBy(() -> businessConfigService.getConfig())
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("business_config");
    }

    @Test
    void laConfiguracionDelPanelIncluyeElMargen() {
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(configConMargen("35.50")));

        AdminBusinessConfigResponse response = businessConfigService.getAdminConfig();

        assertThat(response.name()).isEqualTo("Tano");
        assertThat(response.margenPorcentaje()).isEqualByComparingTo("35.50");
    }

    @Test
    void laConfiguracionDelPanelFallaConResourceNotFoundSiNoHayConfiguracion() {
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.empty());

        assertThatThrownBy(() -> businessConfigService.getAdminConfig())
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateConfig_overwritesAllFields_onTheManagedEntity() {
        BusinessConfig existing = configConMargen("0");
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(existing));

        AdminBusinessConfigResponse response = businessConfigService.updateConfig(new BusinessConfigUpdateRequest(
                "Tano Pizzas",
                "https://res.cloudinary.com/demo/new-logo.png",
                "5493624000000",
                "USD",
                new BigDecimal("40")));

        assertThat(response.name()).isEqualTo("Tano Pizzas");
        assertThat(response.whatsappNumber()).isEqualTo("5493624000000");
        assertThat(response.currency()).isEqualTo("USD");
        assertThat(response.margenPorcentaje()).isEqualByComparingTo("40");
        assertThat(existing.getName()).isEqualTo("Tano Pizzas");
        assertThat(existing.getMargenPorcentaje()).isEqualByComparingTo("40");
    }

    @Test
    void updateConfig_throwsResourceNotFound_whenNoConfigExistsYet() {
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.empty());

        assertThatThrownBy(() -> businessConfigService.updateConfig(pedidoConMargen("0")))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(listaDelProveedorService, never()).recalcularPrecios();
    }

    @Test
    void alCambiarElMargenRecalculaLosPreciosDeLaListaConElMargenNuevo() {
        BusinessConfig existing = configConMargen("30");
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(existing));
        AtomicReference<BigDecimal> margenAlRecalcular = new AtomicReference<>();
        doAnswer(invocation -> {
            margenAlRecalcular.set(existing.getMargenPorcentaje());
            return null;
        }).when(listaDelProveedorService).recalcularPrecios();

        businessConfigService.updateConfig(pedidoConMargen("45"));

        verify(listaDelProveedorService).recalcularPrecios();
        assertThat(margenAlRecalcular.get()).isEqualByComparingTo("45");
    }
}
