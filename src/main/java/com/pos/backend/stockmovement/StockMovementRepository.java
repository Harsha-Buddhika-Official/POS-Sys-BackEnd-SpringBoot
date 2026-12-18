package com.pos.backend.stockmovement;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.Repository;

import java.util.UUID;

public interface StockMovementRepository extends Repository<StockMovement, UUID> {

    StockMovement save(StockMovement movement);

    @EntityGraph(attributePaths = {"product", "createdBy"})
    Page<StockMovement> findByProductId(UUID productId, Pageable pageable);

    @EntityGraph(attributePaths = {"product", "createdBy"})
    Page<StockMovement> findAllBy(Pageable pageable);
}