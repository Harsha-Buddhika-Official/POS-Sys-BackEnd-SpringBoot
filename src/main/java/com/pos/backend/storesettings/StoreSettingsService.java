package com.pos.backend.storesettings;

import com.pos.backend.common.exception.ResourceNotFoundException;
import com.pos.backend.storesettings.dto.StoreSettingsRequest;
import com.pos.backend.storesettings.dto.StoreSettingsResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class StoreSettingsService {

    private final StoreSettingsRepository storeSettingsRepository;

    // No settings row yet -> treated as "cash drawer off"
    public boolean isCashDrawerEnabled() {
        return storeSettingsRepository.findFirstBy()
                .map(StoreSettings::isCashDrawerEnabled)
                .orElse(false);
    }

    public StoreSettingsResponse getSettings() {
        return storeSettingsRepository.findFirstBy()
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Store settings are not configured yet"));
    }

    // Create the single row on first call, update it afterwards
    @Transactional
    public StoreSettingsResponse saveSettings(StoreSettingsRequest request) {
        StoreSettings settings = storeSettingsRepository.findFirstBy()
                .orElseGet(() -> StoreSettings.builder().singleton(true).build());

        boolean drawerBefore = settings.isCashDrawerEnabled();

        settings.setStoreName(request.getStoreName().trim().replaceAll("\\s+", " "));
        settings.setAddress(cleanOptional(request.getAddress()));
        settings.setPhone(cleanOptional(request.getPhone()));
        settings.setCashDrawerEnabled(request.getCashDrawerEnabled());
        settings.setReceiptFooterText(cleanOptional(request.getReceiptFooterText()));

        // saveAndFlush so updatedAt is filled before building the response
        StoreSettings saved = storeSettingsRepository.saveAndFlush(settings);
        if (drawerBefore != saved.isCashDrawerEnabled()) {
            log.info("Cash drawer setting changed to {}", saved.isCashDrawerEnabled());
        }
        return toResponse(saved);
    }

    // blank -> null, otherwise trimmed
    private String cleanOptional(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private StoreSettingsResponse toResponse(StoreSettings s) {
        return StoreSettingsResponse.builder()
                .storeName(s.getStoreName())
                .address(s.getAddress())
                .phone(s.getPhone())
                .cashDrawerEnabled(s.isCashDrawerEnabled())
                .receiptFooterText(s.getReceiptFooterText())
                .updatedAt(s.getUpdatedAt())
                .build();
    }

    public Optional<StoreSettingsResponse> findSettings() {
        return storeSettingsRepository.findFirstBy().map(this::toResponse);
    }
}