package com.pos.backend.product.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.pos.backend.product.DiscountType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProductResponse {
    private UUID id;
    private String sku;
    private String barcode;
    private String name;
    private String description;
    private UUID categoryId;
    private String categoryName;
    private BigDecimal sellingPrice;
    private DiscountType discountType;
    private BigDecimal discountValue;
    private BigDecimal discountPrice;
    private Integer stockQuantity;
    private Integer minimumStock;
    private String status;
    private String imageUrl;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private BigDecimal costPrice;
}