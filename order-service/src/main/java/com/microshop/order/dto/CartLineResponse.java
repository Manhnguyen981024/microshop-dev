package com.microshop.order.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

/** 1 dong gio hang: so luong (order_db) ghep voi ten, gia (product-service). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CartLineResponse {

    private UUID productId;
    private String productName;
    private BigDecimal unitPrice;
    private int quantity;
    private BigDecimal lineTotal;
    /** false neu san pham da ngung ban hoac khong con ton tai -> khong tinh vao tong tien. */
    private boolean available;
}
