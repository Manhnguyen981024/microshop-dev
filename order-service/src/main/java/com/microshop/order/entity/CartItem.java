package com.microshop.order.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * 1 dong trong gio hang: chi luu productId + so luong.
 * Ten, gia KHONG luu o day: lay tu product-service moi lan hien thi (product nam o database khac).
 */
@Entity
@Table(name = "cart_item")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CartItem {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private String userId;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "added_at", nullable = false)
    private Instant addedAt;

    public CartItem(String userId, UUID productId, int quantity) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.productId = productId;
        this.quantity = quantity;
        this.addedAt = Instant.now();
    }

    public void increase(int amount) {
        this.quantity += amount;
    }

    public void changeQuantity(int quantity) {
        this.quantity = quantity;
    }
}
