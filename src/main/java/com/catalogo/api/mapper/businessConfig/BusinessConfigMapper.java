package com.catalogo.api.mapper.businessConfig;

import com.catalogo.api.dto.response.AdminBusinessConfigResponse;
import com.catalogo.api.dto.response.BusinessConfigResponse;
import com.catalogo.api.domain.BusinessConfig;

public interface BusinessConfigMapper {

    BusinessConfigResponse toResponse(BusinessConfig config);

    AdminBusinessConfigResponse toAdminResponse(BusinessConfig config);
}
