package com.microshop.notification.service;

import com.microshop.notification.dto.NotificationResponse;
import com.microshop.notification.event.OrderEvent;

import java.util.List;

/**
 * Tang nghiep vu thong bao. Controller (REST) va OrderEventListener (Kafka) chi phu thuoc vao interface nay.
 */
public interface NotificationService {

    /** 30 thong bao moi nhat cua user (userId = claim "sub" cua JWT). */
    List<NotificationResponse> findMine(String userId);

    /** Tao thong bao tu event order-events (idempotent theo eventId). PaymentRequested bi bo qua. */
    void handle(OrderEvent event);
}
