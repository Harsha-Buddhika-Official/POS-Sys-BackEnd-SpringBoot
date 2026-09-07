package com.pos.backend.category;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CategoryRepository extends JpaRepository<Category, UUID> {

    // Case-insensitive check so "General" and "general" can't both exist.
    Optional<Category> findByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCase(String name);

    // Used to populate the category dropdown on the Add/Edit Product form —
    // only active categories should be selectable there.
    List<Category> findByStatus(String status);
}