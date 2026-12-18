package com.pos.backend.product.dto;

import jakarta.validation.constraints.*;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class StockAdjustmentRequest {

    @NotNull
    @Min(-100000)
    @Max(100000)
    private Integer quantityChange;   // +5 = stock වැඩි, -2 = අඩු

    @NotBlank
    @Size(max = 255)
    private String note;
}