package com.microshop.order.service;

import com.microshop.order.client.ProductClient;
import com.microshop.order.client.ProductInfo;
import com.microshop.order.dto.OrderResponse;
import com.microshop.order.entity.CartItem;
import com.microshop.order.entity.Order;
import com.microshop.order.entity.OrderStatus;
import com.microshop.order.event.OrderEvent;
import com.microshop.order.exception.ConflictException;
import com.microshop.order.exception.InvalidRequestException;
import com.microshop.order.exception.NotFoundException;
import com.microshop.order.messaging.OrderEventPublisher;
import com.microshop.order.repository.CartItemRepository;
import com.microshop.order.repository.OrderRepository;
import com.microshop.order.service.impl.OrderServiceImpl;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Test tang service doc lap voi DB va product-service: repository + client deu duoc mock. */
@ExtendWith(MockitoExtension.class)
class OrderServiceImplTest {

    @Mock
    OrderRepository orderRepository;
    @Mock
    CartItemRepository cartItemRepository;
    @Mock
    ProductClient productClient;
    @Mock
    OrderEventPublisher events;

    OrderServiceImpl service;
    SimpleMeterRegistry metrics;

    @BeforeEach
    void setUp() {
        metrics = new SimpleMeterRegistry();
        service = new OrderServiceImpl(orderRepository, cartItemRepository, productClient, events, metrics);
    }

    private final UUID keyboard = UUID.randomUUID();
    private final UUID mouse = UUID.randomUUID();

    private ProductInfo product(UUID id, String name, long price, boolean active) {
        return ProductInfo.builder().id(id).name(name).price(BigDecimal.valueOf(price)).active(active).build();
    }

    @Test
    void checkoutSnapshotsPriceComputesTotalAndClearsCart() {
        when(cartItemRepository.findByUserIdOrderByAddedAt("u1")).thenReturn(List.of(
                new CartItem("u1", keyboard, 2), new CartItem("u1", mouse, 1)));
        when(productClient.findByIds(anyList())).thenReturn(List.of(
                product(keyboard, "Ban phim", 1_000_000, true), product(mouse, "Chuot", 450_000, true)));

        OrderResponse order = service.checkout("u1", "User 1");

        assertThat(order.getStatus()).isEqualTo("PENDING_PAYMENT");
        assertThat(order.getTotalAmount()).isEqualByComparingTo("2450000");
        assertThat(order.getItems()).hasSize(2);
        assertThat(order.getUsername()).isEqualTo("User 1");
        verify(orderRepository).save(any(Order.class));
        verify(cartItemRepository).deleteByUserId("u1");
        verify(events).publish(isA(OrderEvent.OrderPlaced.class));
        assertThat(metrics.counter("microshop.orders.placed").count()).isEqualTo(1.0);
    }

    @Test
    void checkoutRejectsEmptyCart() {
        when(cartItemRepository.findByUserIdOrderByAddedAt("u1")).thenReturn(List.of());

        assertThatThrownBy(() -> service.checkout("u1", "u1")).isInstanceOf(InvalidRequestException.class);
        verify(orderRepository, never()).save(any());
    }

    @Test
    void checkoutRejectsInactiveProductAndKeepsCart() {
        when(cartItemRepository.findByUserIdOrderByAddedAt("u1")).thenReturn(List.of(new CartItem("u1", keyboard, 1)));
        when(productClient.findByIds(anyList())).thenReturn(List.of(product(keyboard, "Ban phim", 1_000_000, false)));

        assertThatThrownBy(() -> service.checkout("u1", "u1")).isInstanceOf(InvalidRequestException.class);
        verify(orderRepository, never()).save(any());
        verify(cartItemRepository, never()).deleteByUserId(any());
    }

    // ------------------------------------------------------------------ thanh toan

    private Order pendingOrder() {
        Order order = new Order("u1", "User 1");
        order.addItem(keyboard, "Ban phim", BigDecimal.valueOf(1_000_000), 2);
        return order;
    }

    @Test
    void requestPaymentMovesToProcessingAndPublishesPaymentRequested() {
        Order order = pendingOrder();
        when(orderRepository.findByIdAndUserId(order.getId(), "u1")).thenReturn(Optional.of(order));

        OrderResponse response = service.requestPayment(order.getId(), "u1");

        assertThat(response.getStatus()).isEqualTo("PAYMENT_PROCESSING");
        verify(events).publish(isA(OrderEvent.PaymentRequested.class));
    }

    @Test
    void requestPaymentOfPaidOrderIsConflict() {
        Order order = pendingOrder();
        order.moveTo(OrderStatus.PAYMENT_PROCESSING, null);
        order.moveTo(OrderStatus.PAID, null);
        when(orderRepository.findByIdAndUserId(order.getId(), "u1")).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> service.requestPayment(order.getId(), "u1")).isInstanceOf(ConflictException.class);
        verify(events, never()).publish(any());
    }

    @Test
    void requestPaymentOfOtherUsersOrderIsNotFound() {
        UUID id = UUID.randomUUID();
        when(orderRepository.findByIdAndUserId(id, "u2")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.requestPayment(id, "u2")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void retryPaymentAfterFailureIsAllowed() {
        Order order = pendingOrder();
        order.moveTo(OrderStatus.PAYMENT_PROCESSING, null);
        order.moveTo(OrderStatus.PAYMENT_FAILED, "So du khong du");
        when(orderRepository.findByIdAndUserId(order.getId(), "u1")).thenReturn(Optional.of(order));

        OrderResponse response = service.requestPayment(order.getId(), "u1");

        assertThat(response.getStatus()).isEqualTo("PAYMENT_PROCESSING");
        assertThat(response.getFailureReason()).isNull();
    }

    @Test
    void markPaidMovesProcessingToPaidAndPublishesOrderPaid() {
        Order order = pendingOrder();
        order.moveTo(OrderStatus.PAYMENT_PROCESSING, null);
        when(orderRepository.findById(order.getId())).thenReturn(Optional.of(order));

        service.markPaid(order.getId(), order.getTotalAmount());

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
        verify(events).publish(isA(OrderEvent.OrderPaid.class));
    }

    @Test
    void lateOrDuplicatePaymentFailedIsIgnored() {
        Order order = pendingOrder();
        order.moveTo(OrderStatus.PAYMENT_PROCESSING, null);
        order.moveTo(OrderStatus.PAID, null);
        when(orderRepository.findById(order.getId())).thenReturn(Optional.of(order));

        service.markPaymentFailed(order.getId(), "late event");

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
        verify(events, never()).publish(any());
    }
}
