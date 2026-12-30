package com.pos.backend.product.dto;

import com.pos.backend.product.DiscountType;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.UUID;

// No stock / barcode / status here, deliberately: stock changes only through restock,
// sales and adjustments; barcode is system-generated; status only via deactivate/reactivate.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProductUpdateRequest {

    private DiscountType discountType;

    @NotBlank(message = "Name must not be blank")
    @Size(max = 150, message = "Name must not exceed 150 characters")
    private String name;

    @Size(max = 500, message = "Description must not exceed 500 characters")
    private String description;

    @NotNull(message = "Category is required")
    private UUID categoryId;

    @NotNull(message = "Cost price is required")
    @DecimalMin(value = "0.00", message = "Cost price must not be negative")
    @Digits(integer = 17, fraction = 2, message = "Cost price allows at most 2 decimal places")
    private BigDecimal costPrice;

    @NotNull(message = "Selling price is required")
    @DecimalMin(value = "0.00", message = "Selling price must not be negative")
    @Digits(integer = 17, fraction = 2, message = "Selling price allows at most 2 decimal places")
    private BigDecimal sellingPrice;

    @DecimalMin(value = "0.01", message = "Discount must be greater than zero")
    @Digits(integer = 17, fraction = 2, message = "Discount allows at most 2 decimal places")
    private BigDecimal discountValue;

    @AssertTrue(message = "Discount needs both type and value, and must be less than the price (or 100%)")
    public boolean isDiscountValid() {
        if (discountType == null || discountValue == null) {
            return discountType == null && discountValue == null;
        }
        BigDecimal limit = discountType == DiscountType.PERCENTAGE
                ? BigDecimal.valueOf(100)
                : sellingPrice;
        return limit == null || discountValue.compareTo(limit) < 0;
    }

    @NotNull(message = "Minimum stock is required")
    @Min(value = 0, message = "Minimum stock must not be negative")
    private Integer minimumStock;

    @Size(max = 500, message = "Image URL must not exceed 500 characters")
    private String imageUrl;
}