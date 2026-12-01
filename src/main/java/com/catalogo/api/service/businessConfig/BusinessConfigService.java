package com.catalogo.api.service.businessConfig;

import com.catalogo.api.dto.request.BusinessConfigUpdateRequest;
import com.catalogo.api.dto.response.BusinessConfigResponse;
import com.catalogo.api.exception.ResourceNotFoundException;

public interface BusinessConfigService {

    BusinessConfigResponse getConfig();

    BusinessConfigResponse updateConfig(BusinessConfigUpdateRequest request);
}
