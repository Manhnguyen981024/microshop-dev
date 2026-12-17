package com.microshop.payment.repository;

import com.microshop.payment.entity.WalletTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WalletTransactionRepository extends JpaRepository<WalletTransaction, UUID> {

    /** Idempotency: event PaymentRequested nay da xu ly chua. */
    Optional<WalletTransaction> findByEventId(UUID eventId);

    /** Don nay da tru tien thanh cong chua. */
    boolean existsByOrderIdAndTypeAndStatus(UUID orderId, WalletTransaction.Type type, WalletTransaction.Status status);

    List<WalletTransaction> findTop50ByUserIdOrderByCreatedAtDesc(String userId);
}
