package com.microshop.order.messaging;

import com.microshop.order.event.PaymentEvent;
import com.microshop.order.event.Topics;
import com.microshop.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Nhan ket qua thanh toan tu payment-service (topic payment-events). */
@Component
@RequiredArgsConstructor
public class PaymentEventListener {

    private final OrderService orderService;
    private final JsonMapper json;

    @KafkaListener(topics = Topics.PAYMENT_EVENTS)
    public void onPaymentEvent(String message) {
        PaymentEvent event = json.readValue(message, PaymentEvent.class);
        // sealed interface -> switch phai xu ly du moi loai event, thieu la compile loi
        switch (event) {
            case PaymentEvent.PaymentSucceeded e -> orderService.markPaid(e.orderId(), e.amount());
            case PaymentEvent.PaymentFailed e -> orderService.markPaymentFailed(e.orderId(), e.reason());
        }
    }
}
