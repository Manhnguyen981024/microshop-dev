package com.microshop.payment.messaging;

import com.microshop.payment.event.PaymentEvent;
import com.microshop.payment.event.Topics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Gui ket qua thanh toan len topic payment-events. Key = orderId -> moi event cua 1 don vao cung partition (giu thu tu).
 * join(): doi broker xac nhan; gui loi thi listener nem exception -> Kafka giao lai PaymentRequested,
 * WalletService.pay() idempotent nen chi gui lai ket qua cu, khong tru tien lan 2.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentEventPublisher {

    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;

    public void publish(PaymentEvent event) {
        String key = event.orderId().toString();
        String type = event.getClass().getSimpleName();
        log.info("action=KAFKA_PUBLISH_START topic={} key={} eventType={} eventId={} orderId={}",
                Topics.PAYMENT_EVENTS, key, type, event.eventId(), event.orderId());
        try {
            var meta = kafka.send(Topics.PAYMENT_EVENTS, key, json.writeValueAsString(event)).join().getRecordMetadata();
            log.info("action=KAFKA_PUBLISH_SUCCESS topic={} partition={} offset={} key={} eventType={} eventId={} orderId={}",
                    meta.topic(), meta.partition(), meta.offset(), key, type, event.eventId(), event.orderId());
        } catch (RuntimeException ex) {
            log.error("action=KAFKA_PUBLISH_FAILED topic={} key={} eventType={} eventId={} orderId={} error=\"{}\"",
                    Topics.PAYMENT_EVENTS, key, type, event.eventId(), event.orderId(), ex.getMessage(), ex);
            throw ex;
        }
    }
}
