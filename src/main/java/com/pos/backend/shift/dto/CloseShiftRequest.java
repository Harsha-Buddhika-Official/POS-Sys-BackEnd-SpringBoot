package com.pos.backend.shift.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CloseShiftRequest {

    @DecimalMin(value = "0.00", message = "Closing cash must not be negative")
    @Digits(integer = 17, fraction = 2, message = "Closing cash allows at most 2 decimal places")
    private BigDecimal closingCash;
}