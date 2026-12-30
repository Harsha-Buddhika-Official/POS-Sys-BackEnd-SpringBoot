package com.pos.backend.returns;

import com.pos.backend.auth.CustomUserDetails;
import com.pos.backend.returns.dto.CreateExchangeRequest;
import com.pos.backend.returns.dto.ReturnLookupResponse;
import com.pos.backend.returns.dto.ReturnResponse;
import com.pos.backend.returns.dto.ReturnSummaryResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

// HTTP layer only. Cashier and ADMIN may take returns; only ADMIN sees the history.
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

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public PagedModel<ReturnSummaryResponse> getReturns(@RequestParam(defaultValue = "0") int page,
                                                        @RequestParam(defaultValue = "20") int size) {
        return new PagedModel<>(returnService.getReturns(page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ReturnResponse getReturn(@PathVariable UUID id,
                                    @AuthenticationPrincipal CustomUserDetails currentUser) {
        return returnService.getReturn(id, currentUser.getId());
    }
}