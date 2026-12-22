package com.microshop.notification.messaging;

import com.microshop.notification.event.OrderEvent;
import com.microshop.notification.event.Topics;
import com.microshop.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lang nghe topic order-events (dong vai tro "controller" cho Kafka): parse JSON roi giao cho NotificationService.
 * <p>
 * Consumer group "notification-service" doc CUNG topic order-events voi payment-service,
 * nhung moi group nhan 1 ban copy rieng (pub/sub). order-service khong he biet notification-service ton tai:
 * them/bot consumer khong phai sua producer -> loose coupling.
 * <p>
 * Logging: orderId/eventId/eventType dat vao MDC trong luc xu ly -> trace 1 don hang xuyen service tren Kibana.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventListener {

    private final NotificationService notificationService;
    private final JsonMapper json;

    @KafkaListener(topics = Topics.ORDER_EVENTS)
    public void onOrderEvent(ConsumerRecord<String, String> record) {
        log.info("action=KAFKA_CONSUME_RECEIVED topic={} partition={} offset={} key={}",
                record.topic(), record.partition(), record.offset(), record.key());
        OrderEvent event;
        try {
            event = json.readValue(record.value(), OrderEvent.class);
        } catch (RuntimeException ex) {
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
                notificationService.handle(event);
                log.info("action=KAFKA_CONSUME_SUCCESS topic={} offset={} eventType={} eventId={} orderId={} durationMs={}",
                        record.topic(), record.offset(), type, event.eventId(), event.orderId(),
                        System.currentTimeMillis() - start);
            } catch (RuntimeException ex) {
                log.error("action=KAFKA_CONSUME_FAILED topic={} offset={} eventType={} eventId={} orderId={} error=\"{}\"",
                        record.topic(), record.offset(), type, event.eventId(), event.orderId(), ex.getMessage(), ex);
                throw ex;
            }
        }
    }
}
