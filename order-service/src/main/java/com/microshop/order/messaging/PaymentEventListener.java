package com.microshop.order.messaging;

import com.microshop.order.event.PaymentEvent;
import com.microshop.order.event.Topics;
import com.microshop.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Nhan ket qua thanh toan tu payment-service (topic payment-events).
 * <p>
 * Logging: orderId/eventId/eventType duoc dat vao MDC trong luc xu ly -> MOI dong log phat sinh ben trong
 * (ke ca o OrderService) deu mang cac field nay. Bat LOG_FORMAT=ecs thi MDC thanh field JSON rieng,
 * tren Kibana loc {@code orderId:"..."} la thay toan bo hanh trinh cua 1 don qua moi service.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentEventListener {

    private final OrderService orderService;
    private final JsonMapper json;

    @KafkaListener(topics = Topics.PAYMENT_EVENTS)
    public void onPaymentEvent(ConsumerRecord<String, String> record) {
        log.info("action=KAFKA_CONSUME_RECEIVED topic={} partition={} offset={} key={}",
                record.topic(), record.partition(), record.offset(), record.key());
        PaymentEvent event;
        try {
            event = json.readValue(record.value(), PaymentEvent.class);
        } catch (RuntimeException ex) {
            // Khong retry (xem KafkaConfig) -> day thang sang DLT
            log.error("action=KAFKA_CONSUME_PARSE_FAILED topic={} partition={} offset={} key={} error=\"{}\"",
                    record.topic(), record.partition(), record.offset(), record.key(), ex.getMessage(), ex);
            throw ex;
        }
        String type = event.getClass().getSimpleName();
        try (var _ = MDC.putCloseable("orderId", event.orderId().toString());
             var _ = MDC.putCloseable("eventId", event.eventId().toString());
             var _ = MDC.putCloseable("eventType", type)) {
            long start = System.currentTimeMillis();
            log.info("action=KAFKA_CONSUME_START topic={} partition={} offset={} eventType={} eventId={} orderId={}",
                    record.topic(), record.partition(), record.offset(), type, event.eventId(), event.orderId());
            try {
                // sealed interface -> switch phai xu ly du moi loai event, thieu la compile loi
                switch (event) {
                    case PaymentEvent.PaymentSucceeded e -> orderService.markPaid(e.orderId(), e.amount());
                    case PaymentEvent.PaymentFailed e -> orderService.markPaymentFailed(e.orderId(), e.reason());
                }
                log.info("action=KAFKA_CONSUME_SUCCESS topic={} offset={} eventType={} eventId={} orderId={} durationMs={}",
                        record.topic(), record.offset(), type, event.eventId(), event.orderId(),
                        System.currentTimeMillis() - start);
            } catch (RuntimeException ex) {
                // Error handler se retry roi day sang DLT
                log.error("action=KAFKA_CONSUME_FAILED topic={} offset={} eventType={} eventId={} orderId={} error=\"{}\"",
                        record.topic(), record.offset(), type, event.eventId(), event.orderId(), ex.getMessage(), ex);
                throw ex;
            }
        }
    }
}
