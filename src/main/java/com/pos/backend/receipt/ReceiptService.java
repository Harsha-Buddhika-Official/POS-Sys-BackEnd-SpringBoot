package com.pos.backend.receipt;

import com.pos.backend.receipt.dto.ReceiptResponse;
import com.pos.backend.sale.SaleService;
import com.pos.backend.sale.dto.SaleResponse;
import com.pos.backend.storesettings.StoreSettingsService;
import com.pos.backend.storesettings.dto.StoreSettingsResponse;
import com.pos.backend.user.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class ReceiptService {

    private final SaleService saleService;
    private final ReceiptPrintRepository receiptPrintRepository;
    private final StoreSettingsService storeSettingsService;

    // Records the print and returns the receipt data.
    @Transactional
    public ReceiptResponse printReceipt(UUID saleId, UUID actingUserId, Role actingRole) {
        // ownership rule lives in SaleService: someone else's sale -> 404
        SaleResponse sale = saleService.getSale(saleId, actingUserId, actingRole);

        ReceiptPrintType type = receiptPrintRepository.existsBySaleIdAndPrintType(saleId, ReceiptPrintType.ORIGINAL)
                ? ReceiptPrintType.REPRINT
                : ReceiptPrintType.ORIGINAL;

        ReceiptPrint print = receiptPrintRepository.saveAndFlush(ReceiptPrint.builder()
                .saleId(saleId)
                .printedBy(actingUserId)
                .printType(type)
                .build());

        log.info("Receipt {} for sale {} printed by user {}", type, saleId, actingUserId);

        StoreSettingsResponse store = storeSettingsService.findSettings().orElse(null);
        return ReceiptResponse.builder()
                .printType(type)
                .printedAt(print.getPrintedAt())
                .storeName(store == null ? null : store.getStoreName())
                .storeAddress(store == null ? null : store.getAddress())
                .storePhone(store == null ? null : store.getPhone())
                .footerText(store == null ? null : store.getReceiptFooterText())
                .sale(sale)
                .build();
    }
}