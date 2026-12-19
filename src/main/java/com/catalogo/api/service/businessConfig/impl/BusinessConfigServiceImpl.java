package com.catalogo.api.service.businessConfig.impl;

import com.catalogo.api.domain.BusinessConfig;
import com.catalogo.api.dto.request.BusinessConfigUpdateRequest;
import com.catalogo.api.dto.request.MargenRequest;
import com.catalogo.api.dto.response.AdminBusinessConfigResponse;
import com.catalogo.api.dto.response.BusinessConfigResponse;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.mapper.businessConfig.BusinessConfigMapper;
import com.catalogo.api.repository.BusinessConfigRepository;
import com.catalogo.api.service.businessConfig.BusinessConfigService;
import com.catalogo.api.service.listaDelProveedor.ListaDelProveedorService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BusinessConfigServiceImpl implements BusinessConfigService {

    private static final String MONEDA = "ARS";

    private final BusinessConfigRepository businessConfigRepository;
    private final BusinessConfigMapper businessConfigMapper;
    private final ListaDelProveedorService listaDelProveedorService;

    @Override
    @Transactional(readOnly = true)
    public BusinessConfigResponse getConfig() {
        return businessConfigMapper.toResponse(configGuardada(), MONEDA);
    }

    @Override
    @Transactional(readOnly = true)
    public AdminBusinessConfigResponse getAdminConfig() {
        return businessConfigMapper.toAdminResponse(configGuardada(), MONEDA);
    }

    @Override
    @Transactional
    public AdminBusinessConfigResponse updateConfig(BusinessConfigUpdateRequest request) {
        BusinessConfig config = configGuardada();
        if (request.name() != null) {
            config.setName(request.name().strip());
        }
        if (request.logoUrl() != null) {
            config.setLogoUrl(textoOpcional(request.logoUrl()));
        }
        if (request.whatsappNumber() != null) {
            config.setWhatsappNumber(request.whatsappNumber());
        }
        if (request.direccion() != null) {
            config.setDireccion(textoOpcional(request.direccion()));
        }
        if (request.localidad() != null) {
            config.setLocalidad(textoOpcional(request.localidad()));
        }
        if (request.provincia() != null) {
            config.setProvincia(textoOpcional(request.provincia()));
        }
        if (request.horarios() != null) {
            config.setHorarios(textoOpcional(request.horarios()));
        }

        return businessConfigMapper.toAdminResponse(config, MONEDA);
    }

    @Override
    @Transactional
    public AdminBusinessConfigResponse actualizarMargen(MargenRequest request) {
        BusinessConfig config = configGuardada();
        if (config.getMargenPorcentaje() == null
                || config.getMargenPorcentaje().compareTo(request.margenPorcentaje()) != 0) {
            config.setMargenPorcentaje(request.margenPorcentaje());
            listaDelProveedorService.recalcularPrecios();
        }
        return businessConfigMapper.toAdminResponse(config, MONEDA);
    }

    private static String textoOpcional(String texto) {
        return texto.isBlank() ? null : texto.strip();
    }

    private BusinessConfig configGuardada() {
        return businessConfigRepository.findFirstByOrderByIdAsc()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Business config is not set up yet. Insert a row in business_config."));
    }
}
