package com.pos.backend.report.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.UUID;

@Getter
@Builder
public class LowStockResponse {
    private UUID productId;
    private String sku;
    private String name;
    private String categoryName;
    private int stockQuantity;
    private int minimumStock;
    private int shortage;   // minimumStock - stockQuantity (0 = exactly at the minimum, positive = below it)
}