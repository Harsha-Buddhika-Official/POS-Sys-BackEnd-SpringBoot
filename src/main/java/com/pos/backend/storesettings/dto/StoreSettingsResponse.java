package com.pos.backend.storesettings.dto;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class StoreSettingsResponse {
    private String storeName;
    private String address;
    private String phone;
    private boolean cashDrawerEnabled;
    private String receiptFooterText;
    private LocalDateTime updatedAt;
}