package com.pos.backend.customer;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {

    // Duplicate phone checks (create / update)
    boolean existsByPhone(String phone);

    boolean existsByPhoneAndIdNot(String phone, UUID id);

    List<Customer> findAllByOrderByNameAsc();

    List<Customer> findByStatusOrderByNameAsc(String status);

    // Search box: name OR phone contains the keyword, within one status.
    // Written with @Query because "status AND (name OR phone)" needs brackets,
    // which a method name cannot express.
    @Query("""
            SELECT c FROM Customer c
            WHERE c.status = :status
              AND (LOWER(c.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR c.phone LIKE CONCAT('%', :keyword, '%'))
            ORDER BY c.name
            """)
    List<Customer> searchByStatus(@Param("status") String status, @Param("keyword") String keyword);
}