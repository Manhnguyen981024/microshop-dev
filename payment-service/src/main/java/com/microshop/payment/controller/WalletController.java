package com.microshop.payment.controller;

import com.microshop.payment.dto.TopUpRequest;
import com.microshop.payment.dto.TransactionResponse;
import com.microshop.payment.dto.WalletResponse;
import com.microshop.payment.service.WalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Tang controller: chi nhan request, validate, goi service. User lay tu JWT (claim "sub").
 * <pre>
 * GET  /api/wallet                 so du (tu tao vi neu chua co)
 * GET  /api/wallet/transactions    lich su giao dich
 * POST /api/wallet/top-up          nap tien demo {amount}
 * </pre>
 * Thanh toan KHONG co REST endpoint: chi xay ra qua Kafka (PaymentRequested), xem messaging/OrderEventListener.
 */
@RestController
@RequestMapping("/api/wallet")
@RequiredArgsConstructor
@Tag(name = "Wallet", description = "Vi: so du, lich su giao dich, nap tien demo (user lay tu JWT)")
public class WalletController {

    private final WalletService walletService;

    @GetMapping
    @Operation(summary = "So du vi (user moi tu tao vi voi so du demo)")
    public WalletResponse get(@AuthenticationPrincipal Jwt jwt) {
        return walletService.getWallet(jwt.getSubject());
    }

    @GetMapping("/transactions")
    @Operation(summary = "50 giao dich gan nhat")
    public List<TransactionResponse> history(@AuthenticationPrincipal Jwt jwt) {
        return walletService.history(jwt.getSubject());
    }

    @PostMapping("/top-up")
    @Operation(summary = "Nap tien demo")
    @ApiResponse(responseCode = "400", description = "amount thieu hoac nho hon 10000")
    @ApiResponse(responseCode = "422", description = "Vuot qua so tien toi da moi lan nap")
    public WalletResponse topUp(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody TopUpRequest request) {
        return walletService.topUp(jwt.getSubject(), request.getAmount());
    }
}
