package com.microshop.order.service.impl;

import com.microshop.order.exception.NotFoundException;
import com.microshop.order.repository.OrderRepository;
import com.microshop.order.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Thanh toan GIA LAP: chi kiem tra don ton tai roi tra ve thong bao thanh cong.
 * KHONG tru tien, KHONG doi trang thai don (don van o PENDING_PAYMENT).
 * TODO: implement thanh toan that (payment-service + Kafka) roi thay class nay.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MockPaymentServiceImpl implements PaymentService {

    private final OrderRepository orderRepository;

    @Override
    public String pay(UUID orderId, String userId) {
        orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new NotFoundException("Order " + orderId + " not found"));
        log.info("[MOCK] Thanh toan order {} cua user {}", orderId, userId);
        return "Thanh toan thanh cong";
    }
}
