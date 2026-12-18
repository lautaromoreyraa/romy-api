package com.catalogo.api.service.businessConfig;

import com.catalogo.api.dto.request.BusinessConfigUpdateRequest;
import com.catalogo.api.dto.request.MargenRequest;
import com.catalogo.api.dto.response.AdminBusinessConfigResponse;
import com.catalogo.api.dto.response.BusinessConfigResponse;

public interface BusinessConfigService {

    BusinessConfigResponse getConfig();

    AdminBusinessConfigResponse getAdminConfig();

    AdminBusinessConfigResponse updateConfig(BusinessConfigUpdateRequest request);

    AdminBusinessConfigResponse actualizarMargen(MargenRequest request);
}
