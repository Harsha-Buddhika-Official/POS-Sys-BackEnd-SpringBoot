package com.pos.backend.shift.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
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
public class ShiftResponse {
    private UUID id;
    private UUID userId;
    private String username;
    private String userFullName;
    private BigDecimal openingCash;
    private BigDecimal closingCash;
//    private BigDecimal expectedCash;
    private String status;
    private LocalDateTime openedAt;
    private LocalDateTime closedAt;
//    private BigDecimal cashDifference;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private BigDecimal expectedCash;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private BigDecimal cashDifference;
}