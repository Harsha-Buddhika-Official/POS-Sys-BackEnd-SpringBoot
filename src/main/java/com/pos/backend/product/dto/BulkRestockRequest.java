package com.pos.backend.product.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.UUID;

public record BulkRestockRequest(
        @NotEmpty @Size(max = 200) List<@NotNull @Valid Item> items) {

    public record Item(@NotNull UUID productId,
                       @Min(1) @Max(100000) int quantity) {}
}