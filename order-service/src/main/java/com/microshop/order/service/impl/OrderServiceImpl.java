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
        log.info("action=ORDER_CHECKOUT_START userId={} username={}", userId, username);
        List<CartItem> items = cartItemRepository.findByUserIdOrderByAddedAt(userId);
        if (items.isEmpty()) {
            log.warn("action=ORDER_CHECKOUT_REJECTED userId={} reason=CART_EMPTY", userId);
            throw new InvalidRequestException("Gio hang dang trong");
        }
        // Gia lay MOI NHAT tu product-service (khong tin gia client gui len)
        Map<UUID, ProductInfo> products = productClient.findByIds(items.stream().map(CartItem::getProductId).toList())
                .stream().collect(Collectors.toMap(ProductInfo::getId, Function.identity()));

        Order order = new Order(userId, username);
        for (CartItem item : items) {
            ProductInfo p = products.get(item.getProductId());
            if (p == null || !p.isActive()) {
                log.warn("action=ORDER_CHECKOUT_REJECTED userId={} productId={} reason=PRODUCT_NOT_AVAILABLE",
                        userId, item.getProductId());
                throw new InvalidRequestException("San pham " + item.getProductId() + " khong con ban");
            }
            order.addItem(p.getId(), p.getName(), p.getPrice(), item.getQuantity());
        }
        orderRepository.save(order);
        cartItemRepository.deleteByUserId(userId);
        ordersPlaced.increment();

        log.info("action=ORDER_CHECKOUT_SUCCESS orderId={} userId={} username={} itemCount={} totalAmount={} status={}",
                order.getId(), userId, username, order.getItems().size(), order.getTotalAmount(), order.getStatus());
        events.publish(new OrderEvent.OrderPlaced(UUID.randomUUID(), order.getId(), userId, username,
                order.getTotalAmount(), order.getItems().size(), Instant.now()));
        return toResponse(order);
    }

    @Override
    public List<OrderResponse> findMine(String userId) {
        List<OrderResponse> orders = orderRepository.findTop50ByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toResponse).toList();
        log.info("action=ORDER_LIST_MINE userId={} resultCount={}", userId, orders.size());
        return orders;
    }

    @Override
    public OrderResponse getMine(UUID orderId, String userId) {
        OrderResponse order = orderRepository.findByIdAndUserId(orderId, userId).map(this::toResponse)
                .orElseThrow(() -> {
                    log.warn("action=ORDER_GET_NOT_FOUND orderId={} userId={}", orderId, userId);
                    return new NotFoundException("Order " + orderId + " not found");
                });
        log.info("action=ORDER_GET orderId={} userId={} status={}", orderId, userId, order.getStatus());
        return order;
    }

    @Override
    public List<OrderResponse> findAll() {
        List<OrderResponse> orders = orderRepository.findTop100ByOrderByCreatedAtDesc().stream()
                .map(this::toResponse).toList();
        log.info("action=ADMIN_ORDER_LIST resultCount={}", orders.size());
        return orders;
    }

    /** Gui yeu cau thanh toan qua Kafka. Ket qua tra ve BAT DONG BO (client polling GET /api/orders/{id}). */
    @Override
    @Transactional
    public OrderResponse requestPayment(UUID orderId, String userId) {
        log.info("action=ORDER_PAYMENT_REQUEST_START orderId={} userId={}", orderId, userId);
        Order order = orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> {
                    log.warn("action=ORDER_PAYMENT_REQUEST_REJECTED orderId={} userId={} reason=ORDER_NOT_FOUND", orderId, userId);
                    return new NotFoundException("Order " + orderId + " not found");
                });
        OrderStatus previousStatus = order.getStatus();
        if (!order.moveTo(OrderStatus.PAYMENT_PROCESSING, null)) {
            log.warn("action=ORDER_PAYMENT_REQUEST_REJECTED orderId={} userId={} reason=INVALID_STATUS status={}",
                    orderId, userId, previousStatus);
            throw new ConflictException("Order dang o trang thai " + order.getStatus() + ", khong the thanh toan");
        }
        log.info("action=ORDER_PAYMENT_REQUEST_SUCCESS orderId={} userId={} amount={} fromStatus={} toStatus={}",
                orderId, userId, order.getTotalAmount(), previousStatus, order.getStatus());
        events.publish(new OrderEvent.PaymentRequested(UUID.randomUUID(), order.getId(), userId,
                order.getTotalAmount(), Instant.now()));
        return toResponse(order);
    }

    @Override
    @Transactional
    public void markPaid(UUID orderId, BigDecimal amount) {
        log.info("action=ORDER_MARK_PAID_START orderId={} amount={}", orderId, amount);
        orderRepository.findById(orderId).ifPresentOrElse(order -> {
            OrderStatus previousStatus = order.getStatus();
            if (order.moveTo(OrderStatus.PAID, null)) {
                log.info("action=ORDER_MARK_PAID_SUCCESS orderId={} userId={} amount={} fromStatus={} toStatus={}",
                        orderId, order.getUserId(), amount, previousStatus, order.getStatus());
                events.publish(new OrderEvent.OrderPaid(UUID.randomUUID(), orderId, order.getUserId(),
                        order.getUsername(), amount, Instant.now()));
            } else {
                log.warn("action=ORDER_MARK_PAID_IGNORED orderId={} reason=INVALID_STATUS status={}", orderId, previousStatus);
            }
        }, () -> log.warn("action=ORDER_MARK_PAID_IGNORED orderId={} reason=ORDER_NOT_FOUND", orderId));
    }

    @Override
    @Transactional
    public void markPaymentFailed(UUID orderId, String reason) {
        log.info("action=ORDER_MARK_PAYMENT_FAILED_START orderId={} reason=\"{}\"", orderId, reason);
        orderRepository.findById(orderId).ifPresentOrElse(order -> {
            OrderStatus previousStatus = order.getStatus();
            if (order.moveTo(OrderStatus.PAYMENT_FAILED, reason)) {
                log.info("action=ORDER_MARK_PAYMENT_FAILED_SUCCESS orderId={} userId={} fromStatus={} toStatus={} reason=\"{}\"",
                        orderId, order.getUserId(), previousStatus, order.getStatus(), reason);
                events.publish(new OrderEvent.OrderPaymentFailed(UUID.randomUUID(), orderId, order.getUserId(),
                        order.getUsername(), reason, Instant.now()));
            } else {
                log.warn("action=ORDER_MARK_PAYMENT_FAILED_IGNORED orderId={} reason=INVALID_STATUS status={}",
                        orderId, previousStatus);
            }
        }, () -> log.warn("action=ORDER_MARK_PAYMENT_FAILED_IGNORED orderId={} reason=ORDER_NOT_FOUND", orderId));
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
