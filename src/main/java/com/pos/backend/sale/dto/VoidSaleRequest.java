package com.pos.backend.sale.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VoidSaleRequest(
        @NotBlank(message = "A reason is required")
        @Size(max = 255)
        String reason) {}