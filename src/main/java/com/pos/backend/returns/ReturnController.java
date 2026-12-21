package com.pos.backend.returns;

import com.pos.backend.auth.CustomUserDetails;
import com.pos.backend.returns.dto.CreateExchangeRequest;
import com.pos.backend.returns.dto.ReturnLookupResponse;
import com.pos.backend.returns.dto.ReturnResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

// HTTP layer only. Cashier and ADMIN may both take returns (the Service has the rules).
@RestController
@RequestMapping("/api/returns")
@RequiredArgsConstructor
public class ReturnController {

    private final ReturnService returnService;

    // step 1: the cashier types the invoice number from the customer's receipt
    @GetMapping("/lookup")
    public ReturnLookupResponse lookup(@RequestParam String invoiceNo) {
        return returnService.lookup(invoiceNo);
    }

    // step 2: items coming back + replacement items + payment for the difference
    @PostMapping("/exchange")
    public ResponseEntity<ReturnResponse> exchange(@AuthenticationPrincipal CustomUserDetails currentUser,
                                                   @Valid @RequestBody CreateExchangeRequest request) {
        ReturnResponse created = returnService.createExchange(currentUser.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }
}