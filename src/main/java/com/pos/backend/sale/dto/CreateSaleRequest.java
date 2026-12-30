package com.pos.backend.sale.dto;

import com.pos.backend.payment.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CreateSaleRequest(

        UUID customerId,   // null = walk-in customer

        @NotEmpty @Size(max = 100)
        List<@NotNull @Valid Item> items,

        @NotEmpty @Size(max = 5)
        List<@NotNull @Valid Payment> payments) {

    public record Item(
            @NotNull UUID productId,

            @Min(1) @Max(100000)
            int quantity

            // rupees off this whole line (not per unit); null means no discount
//            @DecimalMin(value = "0.00", message = "Discount must not be negative")
//            @Digits(integer = 17, fraction = 2)
//            BigDecimal discount
    ) {}

    public record Payment(
            @NotNull PaymentMethod method,

            // For CASH: the amount the customer HANDED OVER (change is worked out by the server)
            @NotNull
            @DecimalMin(value = "0.01", message = "Amount must be greater than zero")
            @Digits(integer = 17, fraction = 2)
            BigDecimal amount,

            @Size(max = 100)
            String referenceNo
    ) {}   // e.g. card slip number (optional)
}