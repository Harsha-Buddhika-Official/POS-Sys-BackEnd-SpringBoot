package com.pos.backend.storesettings;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface StoreSettingsRepository extends JpaRepository<StoreSettings, UUID> {

    // The table holds at most one row
    Optional<StoreSettings> findFirstBy();
}