package com.pos.backend.sale;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

// Sales are never deleted, so we expose only the methods we need (no delete methods)
public interface SaleRepository extends Repository<Sale, UUID> {

    Sale saveAndFlush(Sale sale);

    // One sale with everything the receipt needs (items are loaded in the same query)
    @EntityGraph(attributePaths = {"user", "customer", "items"})
    Optional<Sale> findWithDetailsById(UUID id);

    // Lists: no "items" here (a collection join breaks paging); the list view needs only the summary
    @EntityGraph(attributePaths = {"user", "customer"})
    Page<Sale> findAllBy(Pageable pageable);

    @EntityGraph(attributePaths = {"user", "customer"})
    Page<Sale> findByUserId(UUID userId, Pageable pageable);

    @EntityGraph(attributePaths = {"user", "customer"})
    List<Sale> findByShiftIdOrderByCreatedAtDesc(UUID shiftId);

    // Next invoice number of the day (1, 2, 3...). ONE atomic statement:
    // first sale of the day inserts 1, later sales add 1. The row stays locked until the
    // calling transaction ends, so two sales can never get the same number,
    // and if the sale fails, the number is rolled back too (no gaps).
    @Query(value = """
            INSERT INTO invoice_counters (counter_date, last_number)
            VALUES (:day, 1)
            ON CONFLICT (counter_date)
            DO UPDATE SET last_number = invoice_counters.last_number + 1
            RETURNING last_number
            """, nativeQuery = true)
    int nextInvoiceNumber(@Param("day") LocalDate day);

    @EntityGraph(attributePaths = {"user", "customer", "items"})
    Optional<Sale> findWithDetailsByInvoiceNo(String invoiceNo);

    Optional<Sale> findById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Sale s WHERE s.id = :id")
    Optional<Sale> findByIdForUpdate(@Param("id") UUID id);
}