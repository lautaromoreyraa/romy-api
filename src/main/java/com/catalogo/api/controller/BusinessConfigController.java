package com.catalogo.api.controller;

import com.catalogo.api.dto.response.BusinessConfigResponse;
import com.catalogo.api.service.businessConfig.BusinessConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/config")
@RequiredArgsConstructor
public class BusinessConfigController {

    private final BusinessConfigService businessConfigService;

    @GetMapping
    public BusinessConfigResponse getConfig() {
        return businessConfigService.getConfig();
    }
}
