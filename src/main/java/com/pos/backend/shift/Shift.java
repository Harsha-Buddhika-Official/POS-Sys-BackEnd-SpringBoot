package com.pos.backend.shift;

import com.pos.backend.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "shifts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Shift {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    // Only filled when the store setting cash_drawer_enabled is on
    @Column(name = "opening_cash", precision = 19, scale = 2)
    private BigDecimal openingCash;

    @Column(name = "closing_cash", precision = 19, scale = 2)
    private BigDecimal closingCash;

    @Column(name = "expected_cash", precision = 19, scale = 2)
    private BigDecimal expectedCash;

    @Column(name = "status", nullable = false, length = 20)
    private String status;   // "OPEN" / "CLOSED"

    @CreationTimestamp
    @Column(name = "opened_at", nullable = false, updatable = false)
    private LocalDateTime openedAt;

    // Set by the Service when the shift is closed
    @Column(name = "closed_at")
    private LocalDateTime closedAt;
}