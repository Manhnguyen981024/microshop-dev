package com.microshop.order.messaging;

import com.microshop.order.event.OrderEvent;
import com.microshop.order.event.Topics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

/**
 * Gui event len Kafka SAU KHI transaction DB commit thanh cong.
 * <ul>
 *   <li>DB rollback -> event khong bao gio duoc gui (khong co "don ma" tren Kafka).</li>
 *   <li>Han che: neu app chet ngay sau commit, truoc khi gui -> mat event.
 *       Giai phap chuan: Transactional Outbox pattern (ngoai pham vi demo nay).</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventPublisher {

    private final ApplicationEventPublisher springEvents;
    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;

    /** Goi trong transaction nghiep vu: chi "ghi nho" event, chua gui. */
    public void publish(OrderEvent event) {
        log.info("action=KAFKA_PUBLISH_QUEUED topic={} eventType={} eventId={} orderId={} userId={} note=WAIT_DB_COMMIT",
                Topics.ORDER_EVENTS, eventType(event), event.eventId(), event.orderId(), event.userId());
        springEvents.publishEvent(event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void sendAfterCommit(OrderEvent event) {
        // Key = orderId: moi event cua cung 1 order vao cung partition -> giu dung thu tu
        String key = event.orderId().toString();
        String type = eventType(event);
        log.info("action=KAFKA_PUBLISH_START topic={} key={} eventType={} eventId={} orderId={} userId={}",
                Topics.ORDER_EVENTS, key, type, event.eventId(), event.orderId(), event.userId());
        kafka.send(Topics.ORDER_EVENTS, key, json.writeValueAsString(event))
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("action=KAFKA_PUBLISH_FAILED topic={} key={} eventType={} eventId={} orderId={} error=\"{}\"",
                                Topics.ORDER_EVENTS, key, type, event.eventId(), event.orderId(), ex.getMessage(), ex);
                    } else {
                        var meta = result.getRecordMetadata();
                        log.info("action=KAFKA_PUBLISH_SUCCESS topic={} partition={} offset={} key={} eventType={} eventId={} orderId={}",
                                meta.topic(), meta.partition(), meta.offset(), key, type, event.eventId(), event.orderId());
                    }
                });
    }

    private static String eventType(OrderEvent event) {
        return event.getClass().getSimpleName();
    }
}
