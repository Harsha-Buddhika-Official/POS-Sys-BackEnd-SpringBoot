package com.pos.backend.storesettings;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StoreSettingsService {

    private final StoreSettingsRepository storeSettingsRepository;

    // No settings row yet -> treated as "cash drawer off"
    public boolean isCashDrawerEnabled() {
        return storeSettingsRepository.findFirstBy()
                .map(StoreSettings::isCashDrawerEnabled)
                .orElse(false);
    }
}