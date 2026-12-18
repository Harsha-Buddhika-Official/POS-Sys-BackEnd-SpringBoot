package com.pos.backend.storesettings;

import com.pos.backend.storesettings.dto.StoreSettingsRequest;
import com.pos.backend.storesettings.dto.StoreSettingsResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/store-settings")
@RequiredArgsConstructor
public class StoreSettingsController {

    private final StoreSettingsService storeSettingsService;

    // any logged-in user (receipts and the shift screen need these)
    @GetMapping
    public StoreSettingsResponse get() {
        return storeSettingsService.getSettings();
    }

    // ADMIN only (SecurityConfig's URL rules don't cover this path, so the annotation is required)
    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    public StoreSettingsResponse save(@Valid @RequestBody StoreSettingsRequest request) {
        return storeSettingsService.saveSettings(request);
    }
}