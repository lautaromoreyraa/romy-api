package com.catalogo.api.service.businessConfig;

import com.catalogo.api.dto.request.BusinessConfigUpdateRequest;
import com.catalogo.api.dto.response.BusinessConfigResponse;
import com.catalogo.api.exception.ResourceNotFoundException;

public interface BusinessConfigService {

    /** @throws ResourceNotFoundException if business_config hasn't been seeded yet. */
    BusinessConfigResponse getConfig();

    /** @throws ResourceNotFoundException if business_config hasn't been seeded yet. */
    BusinessConfigResponse updateConfig(BusinessConfigUpdateRequest request);
}
