package com.catalogo.api.mapper.businessConfig.impl;

import com.catalogo.api.dto.response.AdminBusinessConfigResponse;
import com.catalogo.api.dto.response.BusinessConfigResponse;
import com.catalogo.api.domain.BusinessConfig;
import com.catalogo.api.mapper.businessConfig.BusinessConfigMapper;
import org.springframework.stereotype.Component;

@Component
public class BusinessConfigMapperImpl implements BusinessConfigMapper {

    private static final String MONEDA = "ARS";

    @Override
    public BusinessConfigResponse toResponse(BusinessConfig config) {
        return new BusinessConfigResponse(
                config.getName(),
                config.getLogoUrl(),
                config.getWhatsappNumber(),
                MONEDA,
                config.getDireccion(),
                config.getLocalidad(),
                config.getProvincia(),
                config.getHorarios(),
                config.getPreciosActualizadosEn());
    }

    @Override
    public AdminBusinessConfigResponse toAdminResponse(BusinessConfig config) {
        return new AdminBusinessConfigResponse(
                config.getName(),
                config.getLogoUrl(),
                config.getWhatsappNumber(),
                MONEDA,
                config.getMargenPorcentaje(),
                config.getDireccion(),
                config.getLocalidad(),
                config.getProvincia(),
                config.getHorarios(),
                config.getPreciosActualizadosEn());
    }
}
