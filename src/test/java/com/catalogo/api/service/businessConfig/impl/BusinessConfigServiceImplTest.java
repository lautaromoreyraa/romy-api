package com.catalogo.api.service.businessConfig.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.catalogo.api.dto.request.BusinessConfigUpdateRequest;
import com.catalogo.api.dto.response.BusinessConfigResponse;
import com.catalogo.api.entity.BusinessConfig;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.mapper.businessConfig.impl.BusinessConfigMapperImpl;
import com.catalogo.api.repository.BusinessConfigRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Uses the real BusinessConfigMapperImpl, not a mock -- only the repository
 * (actual I/O) is mocked. The mapper is a pure function; mocking it too
 * would mean these tests stop exercising real mapping and just assert
 * whatever the mock was told to return.
 */
@ExtendWith(MockitoExtension.class)
class BusinessConfigServiceImplTest {

    @Mock
    private BusinessConfigRepository businessConfigRepository;

    private BusinessConfigServiceImpl businessConfigService;

    @BeforeEach
    void setUp() {
        businessConfigService = new BusinessConfigServiceImpl(businessConfigRepository, new BusinessConfigMapperImpl());
    }

    @Test
    void getConfig_returnsMappedResponse_whenConfigExists() {
        BusinessConfig config = BusinessConfig.builder()
                .id(1L)
                .name("Tano")
                .logoUrl("https://res.cloudinary.com/demo/tano-logo.png")
                .whatsappNumber("5493624123456")
                .currency("ARS")
                .build();
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(config));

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
    void updateConfig_overwritesAllFields_onTheManagedEntity() {
        BusinessConfig existing = BusinessConfig.builder()
                .id(1L)
                .name("Tano")
                .whatsappNumber("5493624123456")
                .currency("ARS")
                .build();
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(existing));

        BusinessConfigResponse response = businessConfigService.updateConfig(new BusinessConfigUpdateRequest(
                "Tano Pizzas",
                "https://res.cloudinary.com/demo/new-logo.png",
                "5493624000000",
                "USD"));

        assertThat(response.name()).isEqualTo("Tano Pizzas");
        assertThat(response.whatsappNumber()).isEqualTo("5493624000000");
        assertThat(response.currency()).isEqualTo("USD");
        // The same managed entity was mutated in place, ready for dirty-checking to flush it.
        assertThat(existing.getName()).isEqualTo("Tano Pizzas");
    }

    @Test
    void updateConfig_throwsResourceNotFound_whenNoConfigExistsYet() {
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.empty());

        BusinessConfigUpdateRequest request = new BusinessConfigUpdateRequest(
                "Tano", null, "5493624123456", "ARS");

        assertThatThrownBy(() -> businessConfigService.updateConfig(request))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
