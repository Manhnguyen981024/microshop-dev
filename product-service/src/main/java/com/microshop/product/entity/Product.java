package com.microshop.product.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Entity anh xa bang "product" (schema tao boi Flyway V1__create_product.sql).
 * Chi co @Getter, khong co @Setter/@Data: muon doi du lieu phai goi method nghiep vu (update, deactivate).
 */
@Entity
@Table(name = "product")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)   // JPA can constructor rong, de protected de code khac khong goi
public class Product {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, updatable = false)
    private String sku;

    @Column(nullable = false)
    private String name;

    private String description;

    @Column(nullable = false)
    private BigDecimal price;

    @Column(nullable = false)
    private String category;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Product(String sku, String name, String description, BigDecimal price, String category) {
        this.id = UUID.randomUUID();
        this.sku = sku;
        this.createdAt = Instant.now();
        update(name, description, price, category);
    }

    public void update(String name, String description, BigDecimal price, String category) {
        this.name = name;
        this.description = description;
        this.price = price;
        this.category = category;
        this.updatedAt = Instant.now();
    }

    /** Xoa mem: don hang cu van tham chieu duoc toi san pham. */
    public void deactivate() {
        this.active = false;
        this.updatedAt = Instant.now();
    }
}
