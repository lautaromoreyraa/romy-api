package com.catalogo.api.mapper.businessConfig;

import com.catalogo.api.dto.response.AdminBusinessConfigResponse;
import com.catalogo.api.dto.response.BusinessConfigResponse;
import com.catalogo.api.domain.BusinessConfig;

public interface BusinessConfigMapper {

    BusinessConfigResponse toResponse(BusinessConfig config);

    BusinessConfigResponse toResponse(BusinessConfig config, String currency);

    AdminBusinessConfigResponse toAdminResponse(BusinessConfig config);

    AdminBusinessConfigResponse toAdminResponse(BusinessConfig config, String currency);
}
