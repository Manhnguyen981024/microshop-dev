package com.microshop.order.service;

import com.microshop.order.client.ProductClient;
import com.microshop.order.client.ProductInfo;
import com.microshop.order.dto.OrderResponse;
import com.microshop.order.entity.CartItem;
import com.microshop.order.entity.Order;
import com.microshop.order.exception.InvalidRequestException;
import com.microshop.order.messaging.OrderEventPublisher;
import com.microshop.order.repository.CartItemRepository;
import com.microshop.order.repository.OrderRepository;
import com.microshop.order.service.impl.OrderServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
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

    @InjectMocks
    OrderServiceImpl service;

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
}
