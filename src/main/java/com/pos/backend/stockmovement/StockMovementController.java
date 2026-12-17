package com.pos.backend.stockmovement;

import lombok.RequiredArgsConstructor;
import org.springframework.data.web.PagedModel;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/stock-movements")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class StockMovementController {

    private final StockMovementService stockMovementService;

    @GetMapping
    public PagedModel<StockMovementResponse> getByProduct(
            @RequestParam UUID productId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return new PagedModel<>(stockMovementService.getByProduct(productId, page, size));
    }
}