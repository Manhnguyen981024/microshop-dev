package com.microshop.order.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "orders")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private String userId;

    @Column(nullable = false)
    private String username;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    @Column(name = "total_amount", nullable = false)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "failure_reason")
    private String failureReason;

    /** Optimistic lock: 2 request/event cung sua 1 order -> 1 cai bi loi thay vi ghi de am tham. */
    @Version
    @Getter(AccessLevel.NONE)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Getter(AccessLevel.NONE)   // tu viet getter tra ban sao, khong cho code ngoai sua list
    private List<OrderItem> items = new ArrayList<>();

    public Order(String userId, String username) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.username = username;
        this.status = OrderStatus.PENDING_PAYMENT;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    /** Them dong hang va cong don tong tien. Gia duoc "chup" lai luc dat. */
    public void addItem(UUID productId, String productName, BigDecimal unitPrice, int quantity) {
        items.add(new OrderItem(this, productId, productName, unitPrice, quantity));
        totalAmount = totalAmount.add(unitPrice.multiply(BigDecimal.valueOf(quantity)));
    }

    /** @return false neu khong chuyen duoc (event den tre/trung) -> bo qua, khong nem loi. */
    public boolean moveTo(OrderStatus next, String reason) {
        if (!status.canMoveTo(next)) {
            return false;
        }
        this.status = next;
        this.failureReason = reason;
        this.updatedAt = Instant.now();
        return true;
    }

    public List<OrderItem> getItems() {
        return List.copyOf(items);
    }
}
