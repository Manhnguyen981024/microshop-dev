package com.microshop.payment.messaging;

import com.microshop.payment.event.OrderEvent;
import com.microshop.payment.event.Topics;
import com.microshop.payment.service.WalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lang nghe topic order-events (dong vai tro "controller" cho Kafka). Chi quan tam PaymentRequested, bo qua cac event khac.
 * Xu ly xong (transaction DB da commit trong WalletService.pay) moi gui ket qua len payment-events.
 */
@Component
@RequiredArgsConstructor
public class OrderEventListener {

    private final WalletService walletService;
    private final PaymentEventPublisher publisher;
    private final JsonMapper json;

    @KafkaListener(topics = Topics.ORDER_EVENTS)
    public void onOrderEvent(String message) {
        OrderEvent event = json.readValue(message, OrderEvent.class);
        switch (event) {
            case OrderEvent.PaymentRequested request -> walletService.pay(request).ifPresent(publisher::publish);
            case OrderEvent.OrderPlaced _, OrderEvent.OrderPaid _, OrderEvent.OrderPaymentFailed _ -> {
                // khong lien quan toi payment
            }
        }
    }
}
