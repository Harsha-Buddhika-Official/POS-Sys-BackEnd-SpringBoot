package com.pos.backend.shift.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

// openingCash is required only when the store's cash drawer setting is on (checked in the Service).
// When the drawer is off, send an empty body: {}
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class OpenShiftRequest {

    @DecimalMin(value = "0.00", message = "Opening cash must not be negative")
    @Digits(integer = 17, fraction = 2, message = "Opening cash allows at most 2 decimal places")
    private BigDecimal openingCash;
}