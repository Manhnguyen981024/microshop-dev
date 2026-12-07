package com.microshop.order.service;

import com.microshop.order.client.ProductClient;
import com.microshop.order.client.ProductInfo;
import com.microshop.order.dto.CartResponse;
import com.microshop.order.entity.CartItem;
import com.microshop.order.exception.InvalidRequestException;
import com.microshop.order.repository.CartItemRepository;
import com.microshop.order.service.impl.CartServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CartServiceImplTest {

    @Mock
    CartItemRepository cartItemRepository;
    @Mock
    ProductClient productClient;

    @InjectMocks
    CartServiceImpl service;

    private final UUID keyboard = UUID.randomUUID();
    private final UUID removed = UUID.randomUUID();

    @Test
    void addIncreasesQuantityWhenProductAlreadyInCart() {
        CartItem existing = new CartItem("u1", keyboard, 1);
        when(productClient.findByIds(List.of(keyboard))).thenReturn(List.of(
                ProductInfo.builder().id(keyboard).name("Ban phim").price(BigDecimal.TEN).active(true).build()));
        when(cartItemRepository.findByUserIdAndProductId("u1", keyboard)).thenReturn(Optional.of(existing));

        service.add("u1", keyboard, 2);

        assertThat(existing.getQuantity()).isEqualTo(3);
        verify(cartItemRepository, never()).save(any());
    }

    @Test
    void addRejectsUnknownProduct() {
        when(productClient.findByIds(List.of(keyboard))).thenReturn(List.of());

        assertThatThrownBy(() -> service.add("u1", keyboard, 1)).isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void viewJoinsProductDataAndSkipsUnavailableFromTotal() {
        when(cartItemRepository.findByUserIdOrderByAddedAt("u1")).thenReturn(List.of(
                new CartItem("u1", keyboard, 2), new CartItem("u1", removed, 5)));
        when(productClient.findByIds(anyList())).thenReturn(List.of(
                ProductInfo.builder().id(keyboard).name("Ban phim").price(BigDecimal.valueOf(1000)).active(true).build()));

        CartResponse cart = service.view("u1");

        assertThat(cart.getTotal()).isEqualByComparingTo("2000");
        assertThat(cart.getItems()).hasSize(2);
        assertThat(cart.getItems().get(1).isAvailable()).isFalse();
    }
}
