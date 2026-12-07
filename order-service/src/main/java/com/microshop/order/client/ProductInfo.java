package com.microshop.order.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Ban sao toi gian cua ProductResponse ben product-service: chi lay cac field order-service can.
 * Khong dung chung class/jar voi product-service; field thua trong JSON se bi bo qua.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ProductInfo {

    private UUID id;
    private String sku;
    private String name;
    private BigDecimal price;
    private String category;
    private boolean active;
}
