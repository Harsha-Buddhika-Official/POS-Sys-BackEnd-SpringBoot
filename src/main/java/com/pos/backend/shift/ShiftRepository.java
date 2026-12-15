package com.pos.backend.shift;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShiftRepository extends JpaRepository<Shift, UUID> {

    // A user's current OPEN shift (the DB index guarantees at most one)
    @EntityGraph(attributePaths = "user")
    Optional<Shift> findByUserIdAndStatus(UUID userId, String status);

    // Open-shift check before creating a new one
    boolean existsByUserIdAndStatus(UUID userId, String status);

    // One shift with its user loaded (close, force-close, get by id)
    @EntityGraph(attributePaths = "user")
    Optional<Shift> findWithUserById(UUID id);

    // Admin: every shift, newest first; optionally only OPEN ones (forgotten shifts)
    @EntityGraph(attributePaths = "user")
    List<Shift> findAllByOrderByOpenedAtDesc();

    @EntityGraph(attributePaths = "user")
    List<Shift> findByStatusOrderByOpenedAtDesc(String status);

    // Cashier: own shift history
    @EntityGraph(attributePaths = "user")
    List<Shift> findByUserIdOrderByOpenedAtDesc(UUID userId);
}