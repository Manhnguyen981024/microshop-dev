package com.microshop.payment.service;

import com.microshop.payment.dto.TransactionResponse;
import com.microshop.payment.dto.WalletResponse;
import com.microshop.payment.event.OrderEvent.PaymentRequested;
import com.microshop.payment.event.PaymentEvent;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Tang nghiep vu cua vi. Controller (REST) va OrderEventListener (Kafka) chi phu thuoc vao interface nay.
 * Moi method nhan userId = claim "sub" cua JWT.
 */
public interface WalletService {

    /** So du. User moi chua co vi -> tu tao vi voi so du demo (microshop.wallet.initial-balance). */
    WalletResponse getWallet(String userId);

    /** 50 giao dich gan nhat. */
    List<TransactionResponse> history(String userId);

    /**
     * Nap tien demo.
     * @throws com.microshop.payment.exception.InvalidRequestException vuot qua microshop.wallet.max-top-up
     */
    WalletResponse topUp(String userId, BigDecimal amount);

    /**
     * Xu ly yeu cau thanh toan tu Kafka (idempotent), tra ve event ket qua de gui lai cho order-service.
     * @return rong neu don da duoc tra tien truoc do (khong gui gi them)
     */
    Optional<PaymentEvent> pay(PaymentRequested request);
}
