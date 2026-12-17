package com.microshop.order.service.impl;

import com.microshop.order.client.ProductClient;
import com.microshop.order.client.ProductInfo;
import com.microshop.order.dto.OrderItemResponse;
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
import com.microshop.order.service.OrderService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@Transactional(readOnly = true)
public class OrderServiceImpl implements OrderService {

    private final OrderRepository orderRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductClient productClient;
    private final OrderEventPublisher events;
    /** Custom metric: microshop_orders_placed_total (Prometheus) / microshop.orders.placed (/actuator/metrics). */
    private final Counter ordersPlaced;

    public OrderServiceImpl(OrderRepository orderRepository, CartItemRepository cartItemRepository,
                            ProductClient productClient, OrderEventPublisher events, MeterRegistry metrics) {
        this.orderRepository = orderRepository;
        this.cartItemRepository = cartItemRepository;
        this.productClient = productClient;
        this.events = events;
        this.ordersPlaced = Counter.builder("microshop.orders.placed").description("So don hang da dat").register(metrics);
    }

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
        ordersPlaced.increment();

        log.info("Order {} placed by {} total={}", order.getId(), username, order.getTotalAmount());
        events.publish(new OrderEvent.OrderPlaced(UUID.randomUUID(), order.getId(), userId, username,
                order.getTotalAmount(), order.getItems().size(), Instant.now()));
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

    /** Gui yeu cau thanh toan qua Kafka. Ket qua tra ve BAT DONG BO (client polling GET /api/orders/{id}). */
    @Override
    @Transactional
    public OrderResponse requestPayment(UUID orderId, String userId) {
        Order order = orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new NotFoundException("Order " + orderId + " not found"));
        if (!order.moveTo(OrderStatus.PAYMENT_PROCESSING, null)) {
            throw new ConflictException("Order dang o trang thai " + order.getStatus() + ", khong the thanh toan");
        }
        log.info("Order {} request payment {}", orderId, order.getTotalAmount());
        events.publish(new OrderEvent.PaymentRequested(UUID.randomUUID(), order.getId(), userId,
                order.getTotalAmount(), Instant.now()));
        return toResponse(order);
    }

    @Override
    @Transactional
    public void markPaid(UUID orderId, BigDecimal amount) {
        orderRepository.findById(orderId).ifPresent(order -> {
            if (order.moveTo(OrderStatus.PAID, null)) {
                log.info("Order {} PAID", orderId);
                events.publish(new OrderEvent.OrderPaid(UUID.randomUUID(), orderId, order.getUserId(),
                        order.getUsername(), amount, Instant.now()));
            } else {
                log.warn("Ignore PaymentSucceeded for order {} in status {}", orderId, order.getStatus());
            }
        });
    }

    @Override
    @Transactional
    public void markPaymentFailed(UUID orderId, String reason) {
        orderRepository.findById(orderId).ifPresent(order -> {
            if (order.moveTo(OrderStatus.PAYMENT_FAILED, reason)) {
                log.info("Order {} PAYMENT_FAILED: {}", orderId, reason);
                events.publish(new OrderEvent.OrderPaymentFailed(UUID.randomUUID(), orderId, order.getUserId(),
                        order.getUsername(), reason, Instant.now()));
            } else {
                log.warn("Ignore PaymentFailed for order {} in status {}", orderId, order.getStatus());
            }
        });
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
