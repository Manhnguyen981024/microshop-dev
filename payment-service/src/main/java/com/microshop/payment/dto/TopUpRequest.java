package com.microshop.payment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** Body cua POST /api/wallet/top-up, vd: {"amount": 5000000}. Toi da: microshop.wallet.max-top-up. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TopUpRequest {

    @NotNull
    @DecimalMin("10000")
    private BigDecimal amount;
}
