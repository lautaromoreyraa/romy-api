package com.catalogo.api.service.businessConfig.impl;

import com.catalogo.api.dto.request.BusinessConfigUpdateRequest;
import com.catalogo.api.dto.response.BusinessConfigResponse;
import com.catalogo.api.domain.BusinessConfig;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.mapper.businessConfig.BusinessConfigMapper;
import com.catalogo.api.repository.BusinessConfigRepository;
import com.catalogo.api.service.businessConfig.BusinessConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BusinessConfigServiceImpl implements BusinessConfigService {

    private final BusinessConfigRepository businessConfigRepository;
    private final BusinessConfigMapper businessConfigMapper;

    @Override
    @Transactional(readOnly = true)
    public BusinessConfigResponse getConfig() {
        BusinessConfig config = businessConfigRepository.findFirstByOrderByIdAsc()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Business config is not set up yet. Insert a row in business_config."));

        return businessConfigMapper.toResponse(config);
    }

    @Override
    @Transactional
    public BusinessConfigResponse updateConfig(BusinessConfigUpdateRequest request) {
        BusinessConfig config = businessConfigRepository.findFirstByOrderByIdAsc()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Business config is not set up yet. Insert a row in business_config."));

        config.setName(request.name());
        config.setLogoUrl(request.logoUrl());
        config.setWhatsappNumber(request.whatsappNumber());
        config.setCurrency(request.currency());

        // No explicit save() call needed: `config` is a managed entity
        // inside this @Transactional method, so Hibernate's dirty checking
        // flushes these field changes on commit.
        return businessConfigMapper.toResponse(config);
    }
}
