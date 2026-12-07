package com.microshop.order.service.impl;

import com.microshop.order.client.ProductClient;
import com.microshop.order.client.ProductInfo;
import com.microshop.order.dto.OrderItemResponse;
import com.microshop.order.dto.OrderResponse;
import com.microshop.order.entity.CartItem;
import com.microshop.order.entity.Order;
import com.microshop.order.exception.InvalidRequestException;
import com.microshop.order.exception.NotFoundException;
import com.microshop.order.repository.CartItemRepository;
import com.microshop.order.repository.OrderRepository;
import com.microshop.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OrderServiceImpl implements OrderService {

    private final OrderRepository orderRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductClient productClient;

    @Override
    @Transactional
    public OrderResponse checkout(String userId, String username) {
        List<CartItem> items = cartItemRepository.findByUserIdOrderByAddedAt(userId);
        if (items.isEmpty()) {
            throw new InvalidRequestException("Gio hang dang trong");
        }
        // Gia lay MOI NHAT tu product-service (khong tin gia client gui len)
        Map<UUID, ProductInfo> products = productClient.findByIds(items.stream().map(CartItem::getProductId).toList())
                .stream().collect(Collectors.toMap(ProductInfo::getId, Function.identity()));

        Order order = new Order(userId, username);
        for (CartItem item : items) {
            ProductInfo p = products.get(item.getProductId());
            if (p == null || !p.isActive()) {
                throw new InvalidRequestException("San pham " + item.getProductId() + " khong con ban");
            }
            order.addItem(p.getId(), p.getName(), p.getPrice(), item.getQuantity());
        }
        orderRepository.save(order);
        cartItemRepository.deleteByUserId(userId);

        log.info("Order {} placed by {} total={}", order.getId(), username, order.getTotalAmount());
        return toResponse(order);
    }

    @Override
    public List<OrderResponse> findMine(String userId) {
        return orderRepository.findTop50ByUserIdOrderByCreatedAtDesc(userId).stream().map(this::toResponse).toList();
    }

    @Override
    public OrderResponse getMine(UUID orderId, String userId) {
        return orderRepository.findByIdAndUserId(orderId, userId).map(this::toResponse)
                .orElseThrow(() -> new NotFoundException("Order " + orderId + " not found"));
    }

    @Override
    public List<OrderResponse> findAll() {
        return orderRepository.findTop100ByOrderByCreatedAtDesc().stream().map(this::toResponse).toList();
    }

    private OrderResponse toResponse(Order o) {
        return OrderResponse.builder()
                .id(o.getId())
                .status(o.getStatus().name())
                .totalAmount(o.getTotalAmount())
                .failureReason(o.getFailureReason())
                .items(o.getItems().stream().map(i -> OrderItemResponse.builder()
                        .productId(i.getProductId())
                        .productName(i.getProductName())
                        .unitPrice(i.getUnitPrice())
                        .quantity(i.getQuantity())
                        .build()).toList())
                .createdAt(o.getCreatedAt())
                .updatedAt(o.getUpdatedAt())
                .username(o.getUsername())
                .build();
    }
}
