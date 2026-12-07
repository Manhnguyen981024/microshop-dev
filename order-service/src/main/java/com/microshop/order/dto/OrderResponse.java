package com.microshop.order.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderResponse {

    private UUID id;
    private String status;
    private BigDecimal totalAmount;
    private String failureReason;
    private List<OrderItemResponse> items;
    private Instant createdAt;
    private Instant updatedAt;
    private String username;
}
