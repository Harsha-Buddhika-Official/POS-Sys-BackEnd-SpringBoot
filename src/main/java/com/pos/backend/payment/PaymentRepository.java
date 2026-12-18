package com.pos.backend.payment;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface PaymentRepository extends Repository<Payment, UUID> {

    Payment save(Payment payment);

    List<Payment> findBySaleId(UUID saleId);

    // Shift close: how much of this method (CASH) came in during the shift.
    // Voided sales and non-completed payments are ignored.
    @Query("""
            SELECT COALESCE(SUM(p.amount), 0)
            FROM Payment p
            WHERE p.sale.shift.id = :shiftId
              AND p.method = :method
              AND p.status = 'COMPLETED'
              AND p.sale.status = 'COMPLETED'
            """)
    BigDecimal sumByShiftAndMethod(@Param("shiftId") UUID shiftId,
                                   @Param("method") PaymentMethod method);
}