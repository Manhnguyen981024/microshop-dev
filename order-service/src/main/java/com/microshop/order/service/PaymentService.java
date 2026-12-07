package com.microshop.order.service;

import java.util.UUID;

/**
 * Thanh toan don hang. Hien tai chi co ban gia lap (MockPaymentServiceImpl).
 * Sau nay: thay bang ban that (vd: gui PaymentRequested qua Kafka sang payment-service)
 * ma KHONG phai sua controller, vi controller chi phu thuoc interface nay.
 */
public interface PaymentService {

    /**
     * @return thong bao ket qua thanh toan
     * @throws com.microshop.order.exception.NotFoundException khong co hoac la don cua nguoi khac
     */
    String pay(UUID orderId, String userId);
}
