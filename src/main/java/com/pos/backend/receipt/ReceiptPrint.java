package com.pos.backend.receipt;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Immutable;

import java.time.LocalDateTime;
import java.util.UUID;

// Audit row: who printed which sale's receipt, and when. Never changed after saving.
@Entity
@Immutable
@Table(name = "receipt_prints")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class ReceiptPrint {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "sale_id", nullable = false)
    private UUID saleId;

    @Column(name = "printed_by", nullable = false)
    private UUID printedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "print_type", nullable = false, length = 20)
    private ReceiptPrintType printType;

    @CreationTimestamp
    @Column(name = "printed_at", nullable = false, updatable = false)
    private LocalDateTime printedAt;
}