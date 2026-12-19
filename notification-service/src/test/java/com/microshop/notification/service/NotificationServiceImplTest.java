package com.microshop.notification.service;

import com.microshop.notification.entity.Notification;
import com.microshop.notification.event.OrderEvent;
import com.microshop.notification.repository.NotificationRepository;
import com.microshop.notification.service.impl.NotificationServiceImpl;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationServiceImplTest {

    private final NotificationRepository repo = mock(NotificationRepository.class);
    private final NotificationService service = new NotificationServiceImpl(repo);

    private final UUID orderId = UUID.fromString("abcdef12-0000-0000-0000-000000000000");

    @Test
    void orderPaidCreatesNotification() {
        var event = new OrderEvent.OrderPaid(UUID.randomUUID(), orderId, "u-1", "alice", new BigDecimal("120000"), Instant.now());

        service.handle(event);

        var captor = ArgumentCaptor.forClass(Notification.class);
        verify(repo).save(captor.capture());
        Notification n = captor.getValue();
        assertThat(n.getType()).isEqualTo("ORDER_PAID");
        assertThat(n.getUserId()).isEqualTo("u-1");
        assertThat(n.getEventId()).isEqualTo(event.eventId());
        assertThat(n.getMessage()).contains("#abcdef12").contains("120.000").contains("alice");
    }

    @Test
    void duplicateEventIsIgnored() {
        var event = new OrderEvent.OrderPlaced(UUID.randomUUID(), orderId, "u-1", "alice", BigDecimal.TEN, 2, Instant.now());
        when(repo.existsByEventId(event.eventId())).thenReturn(true);

        service.handle(event);

        verify(repo, never()).save(any());
    }

    @Test
    void paymentRequestedIsNotNotified() {
        service.handle(new OrderEvent.PaymentRequested(UUID.randomUUID(), orderId, "u-1", BigDecimal.TEN, Instant.now()));

        verify(repo, never()).save(any());
    }

    @Test
    void findMineMapsToResponse() {
        var n = new Notification("u-1", orderId, "ORDER_PLACED", "t", "m", UUID.randomUUID());
        when(repo.findTop30ByUserIdOrderByCreatedAtDesc("u-1")).thenReturn(List.of(n));

        var result = service.findMine("u-1");

        assertThat(result).singleElement().satisfies(r -> {
            assertThat(r.getId()).isEqualTo(n.getId());
            assertThat(r.getType()).isEqualTo("ORDER_PLACED");
        });
    }
}
