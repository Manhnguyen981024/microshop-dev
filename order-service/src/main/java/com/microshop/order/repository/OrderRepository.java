package com.microshop.order.repository;

import com.microshop.order.entity.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OrderRepository extends JpaRepository<Order, UUID> {

    List<Order> findTop50ByUserIdOrderByCreatedAtDesc(String userId);

    /** Chi tim trong don CUA user do: don cua nguoi khac coi nhu khong ton tai. */
    Optional<Order> findByIdAndUserId(UUID id, String userId);

    List<Order> findTop100ByOrderByCreatedAtDesc();
}
