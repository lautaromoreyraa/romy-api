package com.catalogo.api.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record MargenRequest(
        @NotNull @DecimalMin("0") @DecimalMax("500") @Digits(integer = 3, fraction = 2) BigDecimal margenPorcentaje) {
}
