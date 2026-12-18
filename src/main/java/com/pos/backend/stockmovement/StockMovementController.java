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

    // GET /api/stock-movements?productId={productId}&page={page}&size={size} //test done
    // GET /api/stock-movements?page={page}&size={size} //test done
    @GetMapping
    public PagedModel<StockMovementResponse> getMovements(
            @RequestParam(required = false) UUID productId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return new PagedModel<>(stockMovementService.getMovements(productId, page, size));
    }
}