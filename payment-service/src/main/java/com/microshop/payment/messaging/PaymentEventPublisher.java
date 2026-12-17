package com.microshop.payment.messaging;

import com.microshop.payment.event.PaymentEvent;
import com.microshop.payment.event.Topics;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Gui ket qua thanh toan len topic payment-events. Key = orderId -> moi event cua 1 don vao cung partition (giu thu tu).
 * join(): doi broker xac nhan; gui loi thi listener nem exception -> Kafka giao lai PaymentRequested,
 * WalletService.pay() idempotent nen chi gui lai ket qua cu, khong tru tien lan 2.
 */
@Component
@RequiredArgsConstructor
public class PaymentEventPublisher {

    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;

    public void publish(PaymentEvent event) {
        kafka.send(Topics.PAYMENT_EVENTS, event.orderId().toString(), json.writeValueAsString(event)).join();
    }
}
