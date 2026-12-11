package com.pos.backend.user;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    // Login lookup (usernames are stored lowercase)
    Optional<User> findByUsername(String username);

    // Create: duplicate username check
    boolean existsByUsername(String username);

    // Protects the system from losing its last active ADMIN
    long countByRoleAndStatus(Role role, String status);

    List<User> findAllByOrderByFullNameAsc();
}