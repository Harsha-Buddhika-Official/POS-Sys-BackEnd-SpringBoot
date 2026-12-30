package com.pos.backend.returns;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.Repository;

import java.util.Optional;
import java.util.UUID;

// Returns are never deleted: only save and read
public interface SaleReturnRepository extends Repository<SaleReturn, UUID> {

    SaleReturn saveAndFlush(SaleReturn saleReturn);

    @EntityGraph(attributePaths = {"sale", "exchangeSale", "user", "items", "items.saleItem"})
    Optional<SaleReturn> findWithDetailsById(UUID id);

    // admin list: no "items" here, so paging happens in the database
    @EntityGraph(attributePaths = {"sale", "exchangeSale", "user"})
    Page<SaleReturn> findAllBy(Pageable pageable);

    // is this sale the "exchange sale" of some return? (such a sale cannot be voided)
    boolean existsByExchangeSaleId(UUID exchangeSaleId);
}