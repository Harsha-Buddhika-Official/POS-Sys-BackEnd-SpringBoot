package com.pos.backend.product;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductRepository extends JpaRepository<Product, UUID> {

    // ---- GET ONE: also used by update and deactivate ----
    @EntityGraph(attributePaths = "category")
    Optional<Product> findWithCategoryById(UUID id);

    // ---- GET ALL products ----
    @EntityGraph(attributePaths = "category")
    List<Product> findAllByOrderByNameAsc();

    @EntityGraph(attributePaths = "category")
    List<Product> findByCategoryIdOrderByNameAsc(UUID categoryId);

    // ---- GET only in-stock products (stockQuantity > 0) ----
    @EntityGraph(attributePaths = "category")
    List<Product> findByStockQuantityGreaterThanOrderByNameAsc(int quantity);

    @EntityGraph(attributePaths = "category")
    List<Product> findByStockQuantityGreaterThanAndCategoryIdOrderByNameAsc(int quantity, UUID categoryId);

    // POS scanner: exact barcode lookup (barcode is UNIQUE, so at most one result)
    @EntityGraph(attributePaths = "category")
    Optional<Product> findByBarcode(String barcode);

    // Used by CategoryService: block deactivating a category that still has ACTIVE products
    long countByCategoryIdAndStatus(UUID categoryId, String status);

    @EntityGraph(attributePaths = "category")
    List<Product> findByStatusAndStockQuantityGreaterThanOrderByNameAsc(String status, int quantity);

    @EntityGraph(attributePaths = "category")
    List<Product> findByStatusAndStockQuantityGreaterThanAndCategoryIdOrderByNameAsc(String status, int quantity, UUID categoryId);

    boolean existsByBarcode(String barcode);
    
    // Atomic stock increase, done in the DB itself (safe even if a sale happens at the same moment)
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Product p SET p.stockQuantity = p.stockQuantity + :quantity, p.updatedAt = :now WHERE p.id = :id")
    int increaseStock(@Param("id") UUID id, @Param("quantity") int quantity, @Param("now") LocalDateTime now);

    // SKU generation: the highest existing SKU for a prefix like "LAP-"
    // (fixed-width zero-padded numbers, so alphabetical order = numeric order)
    Optional<Product> findTopBySkuStartingWithOrderBySkuDesc(String prefix);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
        UPDATE Product p
        SET p.stockQuantity = p.stockQuantity + :delta, p.updatedAt = :now
        WHERE p.id = :id AND p.stockQuantity + :delta >= 0
        """)
    int adjustStock(@Param("id") UUID id, @Param("delta") int delta, @Param("now") LocalDateTime now);

    // Sale: takes stock only if enough is left. ONE statement, so two cashiers can never oversell.
    // 0 rows updated = not enough stock.
    // No clearAutomatically here: the sale being built must stay attached to the session.
    @Modifying(flushAutomatically = true)
    @Query("""
        UPDATE Product p
        SET p.stockQuantity = p.stockQuantity - :qty, p.updatedAt = :now
        WHERE p.id = :id AND p.stockQuantity >= :qty
        """)
    int decreaseStock(@Param("id") UUID id, @Param("qty") int qty, @Param("now") LocalDateTime now);

    // Return: puts units back on the shelf. Like decreaseStock, NO clearAutomatically:
    // the exchange sale is built in the same transaction and must keep its loaded entities.
    @Modifying(flushAutomatically = true)
    @Query("""
        UPDATE Product p
        SET p.stockQuantity = p.stockQuantity + :qty, p.updatedAt = :now
        WHERE p.id = :id
        """)
    int restoreStock(@Param("id") UUID id, @Param("qty") int qty, @Param("now") LocalDateTime now);
}
