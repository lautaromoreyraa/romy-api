package com.catalogo.api.dto.request;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/**
 * The full desired order, expressed as category ids from first to last.
 * The service assigns displayOrder = index in this list, so it must contain
 * every existing category id exactly once -- anything else (missing id,
 * unknown id, duplicate) is rejected rather than silently applied partially.
 */
public record CategoryReorderRequest(@NotEmpty List<Long> orderedIds) {
}
