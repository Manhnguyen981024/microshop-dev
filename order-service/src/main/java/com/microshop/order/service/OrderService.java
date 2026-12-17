package com.microshop.order.service;

import com.microshop.order.dto.OrderResponse;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface OrderService {

    /**
     * Tao don tu gio hang: lay gia moi nhat tu product-service, chup lai vao order_item, xoa gio.
     * @throws com.microshop.order.exception.InvalidRequestException gio trong hoac co san pham ngung ban
     */
    OrderResponse checkout(String userId, String username);

    /** 50 don gan nhat cua user. */
    List<OrderResponse> findMine(String userId);

    /** @throws com.microshop.order.exception.NotFoundException khong co hoac la don cua nguoi khac */
    OrderResponse getMine(UUID orderId, String userId);

    /** 100 don gan nhat cua moi user (trang quan tri). */
    List<OrderResponse> findAll();

    /**
     * Gui yeu cau thanh toan qua Kafka: PENDING_PAYMENT / PAYMENT_FAILED -> PAYMENT_PROCESSING, phat PaymentRequested.
     * Ket qua tra ve BAT DONG BO (client polling GET /api/orders/{id}).
     * @throws com.microshop.order.exception.NotFoundException khong co hoac la don cua nguoi khac
     * @throws com.microshop.order.exception.ConflictException don dang o trang thai khong the thanh toan (vd: PAID)
     */
    OrderResponse requestPayment(UUID orderId, String userId);

    /** Kafka PaymentSucceeded: PAYMENT_PROCESSING -> PAID, phat OrderPaid. Sai trang thai thi bo qua. */
    void markPaid(UUID orderId, BigDecimal amount);

    /** Kafka PaymentFailed: PAYMENT_PROCESSING -> PAYMENT_FAILED, phat OrderPaymentFailed. Sai trang thai thi bo qua. */
    void markPaymentFailed(UUID orderId, String reason);
}
