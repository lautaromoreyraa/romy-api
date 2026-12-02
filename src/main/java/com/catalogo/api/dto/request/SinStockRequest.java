package com.catalogo.api.dto.request;

import jakarta.validation.constraints.NotNull;

public record SinStockRequest(@NotNull Boolean sinStock) {
}
