package com.microshop.notification.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/** 1 thong bao cua user (bang notification). event_id UNIQUE -> event Kafka giao lai khong tao ban trung. */
@Entity
@Table(name = "notification")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)   // JPA can constructor rong
public class Notification {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private String userId;

    @Column(name = "order_id")
    private UUID orderId;

    @Column(nullable = false)
    private String type;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String message;

    @Column(name = "event_id", nullable = false, unique = true)
    private UUID eventId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public Notification(String userId, UUID orderId, String type, String title, String message, UUID eventId) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.orderId = orderId;
        this.type = type;
        this.title = title;
        this.message = message;
        this.eventId = eventId;
        this.createdAt = Instant.now();
    }
}
