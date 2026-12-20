package com.pos.backend.returns;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.Repository;

import java.util.Optional;
import java.util.UUID;

// Returns are never deleted: only save and read
public interface SaleReturnRepository extends Repository<SaleReturn, UUID> {

    SaleReturn saveAndFlush(SaleReturn saleReturn);

    @EntityGraph(attributePaths = {"sale", "exchangeSale", "user", "items", "items.saleItem"})
    Optional<SaleReturn> findWithDetailsById(UUID id);
}