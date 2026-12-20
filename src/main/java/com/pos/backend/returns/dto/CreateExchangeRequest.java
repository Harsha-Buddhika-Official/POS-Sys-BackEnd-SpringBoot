package com.pos.backend.returns.dto;

import com.pos.backend.returns.ReturnReason;
import com.pos.backend.sale.dto.CreateSaleRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;
import java.util.UUID;

// One request = the whole exchange: items coming back + the replacement items + the payment for the difference.
public record CreateExchangeRequest(

        @NotNull UUID saleId,   // the ORIGINAL sale

        @NotNull ReturnReason reason,

        @NotEmpty @Size(max = 100)
        List<@NotNull @Valid ReturnedItem> returnedItems,

        // the replacement items: same shape as a normal checkout item (price comes from the DB)
        @NotEmpty @Size(max = 100)
        List<CreateSaleRequest.@NotNull @Valid Item> newItems,

        UUID customerId,   // optional, like a normal sale (null = walk-in)

        // Payment for the price DIFFERENCE only. Can be empty when the values are equal.
        @Size(max = 5)
        List<CreateSaleRequest.@NotNull @Valid Payment> payments) {

    public record ReturnedItem(
            @NotNull UUID saleItemId,   // a line of the original sale (not a product id)

            @Min(1) @Max(100000)
            int quantity) {}
}