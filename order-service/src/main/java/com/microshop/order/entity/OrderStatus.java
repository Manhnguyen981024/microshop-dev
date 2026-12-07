package com.microshop.order.entity;

import java.util.Set;

/**
 * Vong doi don hang (giu nguyen nhu project goc de sau nay noi payment that):
 * <pre>
 *  POST /api/orders          (thanh toan)                 (ket qua tu payment-service)
 *  ----------------> PENDING_PAYMENT ----------> PAYMENT_PROCESSING ----------> PAID
 *                                                       |   ^
 *                                                       v   |  thanh toan lai
 *                                                  PAYMENT_FAILED
 * </pre>
 * Hien tai payment chua implement nen don moi luon o PENDING_PAYMENT.
 */
public enum OrderStatus {
    PENDING_PAYMENT,
    PAYMENT_PROCESSING,
    PAID,
    PAYMENT_FAILED;

    public boolean canMoveTo(OrderStatus next) {
        return switch (this) {
            case PENDING_PAYMENT, PAYMENT_FAILED -> next == PAYMENT_PROCESSING;
            case PAYMENT_PROCESSING -> Set.of(PAID, PAYMENT_FAILED).contains(next);
            case PAID -> false;
        };
    }
}
