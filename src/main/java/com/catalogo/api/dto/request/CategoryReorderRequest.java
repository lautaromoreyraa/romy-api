package com.catalogo.api.dto.request;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record CategoryReorderRequest(@NotEmpty List<Long> orderedIds) {
}
