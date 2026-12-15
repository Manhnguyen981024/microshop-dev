package com.microshop.auth.repository;

import com.microshop.auth.entity.SigningKey;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SigningKeyRepository extends JpaRepository<SigningKey, String> {

    /** Khoa moi nhat: SELECT ... ORDER BY created_at DESC LIMIT 1. */
    Optional<SigningKey> findFirstByOrderByCreatedAtDesc();
}
