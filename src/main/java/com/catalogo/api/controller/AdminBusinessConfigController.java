package com.catalogo.api.controller;

import com.catalogo.api.dto.request.BusinessConfigUpdateRequest;
import com.catalogo.api.dto.request.MargenRequest;
import com.catalogo.api.dto.response.AdminBusinessConfigResponse;
import com.catalogo.api.service.businessConfig.BusinessConfigService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/business-config")
@RequiredArgsConstructor
public class AdminBusinessConfigController {

    private final BusinessConfigService businessConfigService;

    @GetMapping
    public AdminBusinessConfigResponse getAdminConfig() {
        return businessConfigService.getAdminConfig();
    }

    @PutMapping
    public AdminBusinessConfigResponse updateConfig(@Valid @RequestBody BusinessConfigUpdateRequest request) {
        return businessConfigService.updateConfig(request);
    }

    @PutMapping("/margen")
    public AdminBusinessConfigResponse actualizarMargen(@Valid @RequestBody MargenRequest request) {
        return businessConfigService.actualizarMargen(request);
    }
}
