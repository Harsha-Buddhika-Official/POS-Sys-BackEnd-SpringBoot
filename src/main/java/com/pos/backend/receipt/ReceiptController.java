package com.pos.backend.receipt;

import com.pos.backend.auth.CustomUserDetails;
import com.pos.backend.receipt.dto.ReceiptResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/sales")
@RequiredArgsConstructor
public class ReceiptController {

    private final ReceiptService receiptService;

    // print (first time = ORIGINAL, later = REPRINT)
    @PostMapping("/{saleId}/receipt")
    public ReceiptResponse print(@PathVariable UUID saleId,
                                 @AuthenticationPrincipal CustomUserDetails currentUser) {
        return receiptService.printReceipt(saleId, currentUser.getId(), currentUser.getRole());
    }
}