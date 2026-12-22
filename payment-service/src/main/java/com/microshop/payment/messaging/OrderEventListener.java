package com.microshop.payment.messaging;

import com.microshop.payment.event.OrderEvent;
import com.microshop.payment.event.Topics;
import com.microshop.payment.service.WalletService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lang nghe topic order-events (dong vai tro "controller" cho Kafka). Chi quan tam PaymentRequested, bo qua cac event khac.
 * Xu ly xong (transaction DB da commit trong WalletService.pay) moi gui ket qua len payment-events.
 * <p>
 * Logging: orderId/eventId/eventType dat vao MDC trong luc xu ly -> moi dong log ben trong (WalletService,
 * PaymentEventPublisher) deu mang cac field nay -> trace 1 don hang xuyen service tren Kibana.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventListener {

    private final WalletService walletService;
    private final PaymentEventPublisher publisher;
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
            try {
                switch (event) {
                    case OrderEvent.PaymentRequested request -> {
                        log.info("action=KAFKA_CONSUME_START topic={} partition={} offset={} eventType={} eventId={} orderId={}",
                                record.topic(), record.partition(), record.offset(), type, event.eventId(), event.orderId());
                        walletService.pay(request).ifPresent(publisher::publish);
                        log.info("action=KAFKA_CONSUME_SUCCESS topic={} offset={} eventType={} eventId={} orderId={} durationMs={}",
                                record.topic(), record.offset(), type, event.eventId(), event.orderId(),
                                System.currentTimeMillis() - start);
                    }
                    case OrderEvent.OrderPlaced _, OrderEvent.OrderPaid _, OrderEvent.OrderPaymentFailed _ ->
                        // khong lien quan toi payment
                            log.debug("action=KAFKA_CONSUME_IGNORED topic={} offset={} eventType={} eventId={} orderId={}",
                                    record.topic(), record.offset(), type, event.eventId(), event.orderId());
                }
            } catch (RuntimeException ex) {
                // Error handler se retry roi day sang DLT
                log.error("action=KAFKA_CONSUME_FAILED topic={} offset={} eventType={} eventId={} orderId={} error=\"{}\"",
                        record.topic(), record.offset(), type, event.eventId(), event.orderId(), ex.getMessage(), ex);
                throw ex;
            }
        }
    }
}
