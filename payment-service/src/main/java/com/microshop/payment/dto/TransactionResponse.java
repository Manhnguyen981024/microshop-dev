package com.microshop.payment.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** 1 dong lich su giao dich (nap tien hoac thanh toan). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransactionResponse {

    private UUID id;
    private String type;        // TOP_UP | PAYMENT
    private BigDecimal amount;
    private String status;      // SUCCESS | FAILED
    private UUID orderId;
    private String reason;
    private Instant createdAt;
}
