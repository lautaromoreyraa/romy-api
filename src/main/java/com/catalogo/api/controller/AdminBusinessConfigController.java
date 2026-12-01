package com.catalogo.api.controller;

import com.catalogo.api.dto.request.BusinessConfigUpdateRequest;
import com.catalogo.api.dto.response.BusinessConfigResponse;
import com.catalogo.api.service.businessConfig.BusinessConfigService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Everything under /api/admin/** requires a valid JWT -- enforced by
 * SecurityConfig's URL pattern matching, not by anything in this class.
 */
@RestController
@RequestMapping("/api/admin/business-config")
@RequiredArgsConstructor
public class AdminBusinessConfigController {

    private final BusinessConfigService businessConfigService;

    @PutMapping
    public BusinessConfigResponse updateConfig(@Valid @RequestBody BusinessConfigUpdateRequest request) {
        return businessConfigService.updateConfig(request);
    }
}
