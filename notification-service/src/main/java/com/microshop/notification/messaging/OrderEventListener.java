package com.microshop.notification.messaging;

import com.microshop.notification.event.OrderEvent;
import com.microshop.notification.event.Topics;
import com.microshop.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lang nghe topic order-events (dong vai tro "controller" cho Kafka): parse JSON roi giao cho NotificationService.
 * <p>
 * Consumer group "notification-service" doc CUNG topic order-events voi payment-service,
 * nhung moi group nhan 1 ban copy rieng (pub/sub). order-service khong he biet notification-service ton tai:
 * them/bot consumer khong phai sua producer -> loose coupling.
 */
@Component
@RequiredArgsConstructor
public class OrderEventListener {

    private final NotificationService notificationService;
    private final JsonMapper json;

    @KafkaListener(topics = Topics.ORDER_EVENTS)
    public void onOrderEvent(String message) {
        notificationService.handle(json.readValue(message, OrderEvent.class));
    }
}
