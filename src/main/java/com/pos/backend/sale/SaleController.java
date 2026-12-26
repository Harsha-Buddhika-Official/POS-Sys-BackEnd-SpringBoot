package com.pos.backend.sale;

import com.pos.backend.auth.CustomUserDetails;
import com.pos.backend.sale.dto.CreateSaleRequest;
import com.pos.backend.sale.dto.SaleResponse;
import com.pos.backend.sale.dto.SaleSummaryResponse;
import com.pos.backend.sale.dto.VoidSaleRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

// HTTP layer only: reads the logged-in user, calls the Service, picks the status code.
// Cashier and ADMIN can both sell; the Service decides what each may read.
@RestController
@RequestMapping("/api/sales")
@RequiredArgsConstructor
public class SaleController {

    private final SaleService saleService;

    // checkout
    @PostMapping
    public ResponseEntity<SaleResponse> create(@AuthenticationPrincipal CustomUserDetails currentUser,
                                               @Valid @RequestBody CreateSaleRequest request) {
        SaleResponse created = saleService.createSale(currentUser.getId(), request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.getId())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    // my sales (ADMIN: all sales), newest first
    @GetMapping
    public PagedModel<SaleSummaryResponse> list(@AuthenticationPrincipal CustomUserDetails currentUser,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return new PagedModel<>(
                saleService.getSales(currentUser.getId(), currentUser.getRole(), page, size));
    }

    // one sale with items and payments
    @GetMapping("/{id}")
    public SaleResponse getById(@PathVariable UUID id,
                                @AuthenticationPrincipal CustomUserDetails currentUser) {
        return saleService.getSale(id, currentUser.getId(), currentUser.getRole());
    }

    // ADMIN only: cancel a sale made by mistake (only while its shift is still open)
    @PatchMapping("/{id}/void")
    @PreAuthorize("hasRole('ADMIN')")
    public SaleResponse voidSale(@PathVariable UUID id,
                                 @AuthenticationPrincipal CustomUserDetails currentUser,
                                 @Valid @RequestBody VoidSaleRequest request) {
        return saleService.voidSale(id, currentUser.getId(), request.reason());
    }
}