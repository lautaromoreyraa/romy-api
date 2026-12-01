package com.catalogo.api.mapper.businessConfig;

import com.catalogo.api.dto.response.BusinessConfigResponse;
import com.catalogo.api.entity.BusinessConfig;

/**
 * Entity-to-DTO mapping for BusinessConfig, kept out of
 * BusinessConfigServiceImpl so mapping and business logic can change (and
 * be tested) independently. Every domain in this template follows the same
 * split -- see mapper/category and mapper/product.
 */
public interface BusinessConfigMapper {

    BusinessConfigResponse toResponse(BusinessConfig config);
}
