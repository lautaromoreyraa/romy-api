package com.catalogo.api.service.businessConfig.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.catalogo.api.dto.request.BusinessConfigUpdateRequest;
import com.catalogo.api.dto.request.MargenRequest;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BusinessConfigServiceImplTest {

    @Mock
    private BusinessConfigRepository businessConfigRepository;

    @Mock
    private ListaDelProveedorService listaDelProveedorService;

    private BusinessConfigServiceImpl businessConfigService;

    private static final String DIRECCION = "Av. 9 de Julio 1234, Resistencia";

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
                .direccion(DIRECCION)
                .build();
    }

    private static BusinessConfigUpdateRequest pedidoConDireccion(String direccion) {
        return new BusinessConfigUpdateRequest(
                "Tano", "https://res.cloudinary.com/demo/tano-logo.png", "5493624123456",
                direccion, null, null, null);
    }

    @Test
    void actualizarSoloHorariosConservaLosDatosDeContactoYElLogo() {
        var negocio = configConMargen("40");
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(negocio));
        var cambio = new BusinessConfigUpdateRequest(null, null, null, null, null, null, "Lunes");

        var respuesta = businessConfigService.updateConfig(cambio);

        assertThat(respuesta.horarios()).isEqualTo("Lunes");
        assertThat(respuesta.logoUrl()).isEqualTo("https://res.cloudinary.com/demo/tano-logo.png");
        assertThat(respuesta.name()).isEqualTo("Tano");
        assertThat(respuesta.whatsappNumber()).isEqualTo("5493624123456");
        assertThat(respuesta.direccion()).isEqualTo(DIRECCION);
    }

    @Test
    void getConfig_returnsMappedResponse_whenConfigExists() {
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(configConMargen("40")));

        BusinessConfigResponse response = businessConfigService.getConfig();

        assertThat(response.name()).isEqualTo("Tano");
        assertThat(response.whatsappNumber()).isEqualTo("5493624123456");
        assertThat(response.currency()).isEqualTo("ARS");
        assertThat(response.direccion()).isEqualTo(DIRECCION);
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
    void actualizarLosDatosDelNegocioConservaMargenYMoneda() {
        BusinessConfig existing = configConMargen("27.50");
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(existing));

        AdminBusinessConfigResponse response = businessConfigService.updateConfig(new BusinessConfigUpdateRequest(
                "Tano Pizzas",
                "https://res.cloudinary.com/demo/new-logo.png",
                "5493624000000",
                "Güemes 456", "Resistencia", "Chaco", "Lunes a viernes de 8 a 12"));

        assertThat(response.name()).isEqualTo("Tano Pizzas");
        assertThat(response.whatsappNumber()).isEqualTo("5493624000000");
        assertThat(response.currency()).isEqualTo("ARS");
        assertThat(existing.getCurrency()).isEqualTo("ARS");
        verify(listaDelProveedorService, never()).recalcularPrecios();
        assertThat(response.margenPorcentaje()).isEqualByComparingTo("27.50");
        assertThat(existing.getName()).isEqualTo("Tano Pizzas");
        assertThat(existing.getMargenPorcentaje()).isEqualByComparingTo("27.50");
        assertThat(response.direccion()).isEqualTo("Güemes 456");
        assertThat(existing.getDireccion()).isEqualTo("Güemes 456");
        assertThat(response.localidad()).isEqualTo("Resistencia");
        assertThat(response.provincia()).isEqualTo("Chaco");
        assertThat(response.horarios()).isEqualTo("Lunes a viernes de 8 a 12");
        assertThat(existing.getLocalidad()).isEqualTo("Resistencia");
        assertThat(existing.getProvincia()).isEqualTo("Chaco");
        assertThat(existing.getHorarios()).isEqualTo("Lunes a viernes de 8 a 12");
    }

    @Test
    void updateConfig_throwsResourceNotFound_whenNoConfigExistsYet() {
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.empty());

        assertThatThrownBy(() -> businessConfigService.updateConfig(pedidoConDireccion(null)))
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

        existing.setLocalidad("Resistencia");
        existing.setProvincia("Chaco");
        existing.setHorarios("Lunes a viernes");
        AdminBusinessConfigResponse anterior = businessConfigService.getAdminConfig();

        businessConfigService.actualizarMargen(new MargenRequest(new BigDecimal("45")));

        assertThat(businessConfigService.getAdminConfig()).usingRecursiveComparison()
                .ignoringFields("margenPorcentaje", "preciosActualizadosEn")
                .isEqualTo(anterior);
        assertThat(existing.getMargenPorcentaje()).isEqualByComparingTo("45");

        verify(listaDelProveedorService).recalcularPrecios();
        assertThat(margenAlRecalcular.get()).isEqualByComparingTo("45");
    }

    @Test
    void elPanelYElCatalogoSiempreInformanPesosArgentinos() {
        BusinessConfig config = configConMargen("30");
        config.setCurrency("USD");
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(config));

        assertThat(businessConfigService.getConfig().currency()).isEqualTo("ARS");
        assertThat(businessConfigService.getAdminConfig().currency()).isEqualTo("ARS");
    }

    @Test
    void laConfiguracionDelPanelIncluyeLaDireccion() {
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(configConMargen("40")));

        assertThat(businessConfigService.getAdminConfig().direccion()).isEqualTo(DIRECCION);
    }

    @Test
    void actualizarConUnaDireccionNuevaLaGuarda() {
        BusinessConfig existing = configConMargen("40");
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(existing));

        AdminBusinessConfigResponse response = businessConfigService.updateConfig(pedidoConDireccion("Güemes 456"));

        assertThat(existing.getDireccion()).isEqualTo("Güemes 456");
        assertThat(response.direccion()).isEqualTo("Güemes 456");
    }

    @Test
    void actualizarSinDireccionConservaLaQueHabia() {
        BusinessConfig existing = configConMargen("40");
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(existing));

        AdminBusinessConfigResponse response = businessConfigService.updateConfig(pedidoConDireccion(null));

        assertThat(existing.getDireccion()).isEqualTo(DIRECCION);
        assertThat(response.direccion()).isEqualTo(DIRECCION);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   ", "\t", " \n "})
    void actualizarConLaDireccionEnBlancoLaBorra(String enBlanco) {
        BusinessConfig existing = configConMargen("40");
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(existing));

        AdminBusinessConfigResponse response = businessConfigService.updateConfig(pedidoConDireccion(enBlanco));

        assertThat(existing.getDireccion()).isNull();
        assertThat(response.direccion()).isNull();
    }

    @Test
    void actualizarSoloLaDireccionNoRecalculaLosPrecios() {
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(configConMargen("40")));

        businessConfigService.updateConfig(pedidoConDireccion("Güemes 456"));

        verify(listaDelProveedorService, never()).recalcularPrecios();
    }

    private static BusinessConfigUpdateRequest pedidoConLugarYHorarios(String localidad, String provincia, String horarios) {
        return new BusinessConfigUpdateRequest(
                "Tano", "https://res.cloudinary.com/demo/tano-logo.png", "5493624123456",
                null, localidad, provincia, horarios);
    }

    private static BusinessConfig configConLugarYHorarios() {
        BusinessConfig config = configConMargen("40");
        config.setLocalidad("Resistencia");
        config.setProvincia("Chaco");
        config.setHorarios("Lunes a viernes de 8 a 12");
        return config;
    }

    @Test
    void sinLocalidadProvinciaNiHorariosEnElPedidoQuedanLosQueHabia() {
        BusinessConfig existing = configConLugarYHorarios();
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(existing));

        businessConfigService.updateConfig(pedidoConLugarYHorarios(null, null, null));

        assertThat(existing.getLocalidad()).isEqualTo("Resistencia");
        assertThat(existing.getProvincia()).isEqualTo("Chaco");
        assertThat(existing.getHorarios()).isEqualTo("Lunes a viernes de 8 a 12");
    }

    @Test
    void localidadProvinciaYHorariosEnBlancoSeBorran() {
        BusinessConfig existing = configConLugarYHorarios();
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(existing));

        businessConfigService.updateConfig(pedidoConLugarYHorarios("  ", "", " "));

        assertThat(existing.getLocalidad()).isNull();
        assertThat(existing.getProvincia()).isNull();
        assertThat(existing.getHorarios()).isNull();
    }

    @Test
    void sacaLosEspaciosDeLasPuntasPeroRespetaLosRenglonesDeLosHorarios() {
        BusinessConfig existing = configConMargen("40");
        when(businessConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(existing));

        businessConfigService.updateConfig(pedidoConLugarYHorarios(
                "  Resistencia ", " Chaco", "  Lunes a viernes de 8 a 12\nSábados de 9 a 13  "));

        assertThat(existing.getLocalidad()).isEqualTo("Resistencia");
        assertThat(existing.getProvincia()).isEqualTo("Chaco");
        assertThat(existing.getHorarios()).isEqualTo("Lunes a viernes de 8 a 12\nSábados de 9 a 13");
    }
}
