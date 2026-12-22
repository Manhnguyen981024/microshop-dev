package com.microshop.order.service.impl;

import com.microshop.order.client.ProductClient;
import com.microshop.order.client.ProductInfo;
import com.microshop.order.dto.CartLineResponse;
import com.microshop.order.dto.CartResponse;
import com.microshop.order.entity.CartItem;
import com.microshop.order.exception.InvalidRequestException;
import com.microshop.order.exception.NotFoundException;
import com.microshop.order.repository.CartItemRepository;
import com.microshop.order.service.CartService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CartServiceImpl implements CartService {

    private final CartItemRepository cartItemRepository;
    private final ProductClient productClient;

    /**
     * Ghep du lieu tu 2 service: so luong (order_db) + ten/gia (goi REST sang product-service).
     * Day la cach "join" du lieu trong microservices - khong the JOIN 2 database bang SQL.
     */
    @Override
    public CartResponse view(String userId) {
        List<CartItem> items = cartItemRepository.findByUserIdOrderByAddedAt(userId);
        if (items.isEmpty()) {
            log.info("action=CART_VIEW userId={} itemCount=0 total=0", userId);
            return CartResponse.builder().items(List.of()).total(BigDecimal.ZERO).build();
        }
        Map<UUID, ProductInfo> products = loadProducts(items);
        List<CartLineResponse> lines = items.stream().map(item -> toLine(item, products.get(item.getProductId()))).toList();
        BigDecimal total = lines.stream().map(CartLineResponse::getLineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        log.info("action=CART_VIEW userId={} itemCount={} total={}", userId, lines.size(), total);
        return CartResponse.builder().items(lines).total(total).build();
    }

    @Override
    @Transactional
    public void add(String userId, UUID productId, int quantity) {
        log.info("action=CART_ADD_START userId={} productId={} quantity={}", userId, productId, quantity);
        ProductInfo product = productClient.findByIds(List.of(productId)).stream().findFirst()
                .filter(ProductInfo::isActive)
                .orElseThrow(() -> {
                    log.warn("action=CART_ADD_REJECTED userId={} productId={} reason=PRODUCT_NOT_AVAILABLE", userId, productId);
                    return new InvalidRequestException("San pham " + productId + " khong ton tai hoac ngung ban");
                });
        cartItemRepository.findByUserIdAndProductId(userId, product.getId())
                .ifPresentOrElse(item -> item.increase(quantity),
                        () -> cartItemRepository.save(new CartItem(userId, product.getId(), quantity)));
        log.info("action=CART_ADD_SUCCESS userId={} productId={} quantity={}", userId, productId, quantity);
    }

    @Override
    @Transactional
    public void updateQuantity(String userId, UUID productId, int quantity) {
        CartItem item = cartItemRepository.findByUserIdAndProductId(userId, productId)
                .orElseThrow(() -> {
                    log.warn("action=CART_UPDATE_REJECTED userId={} productId={} reason=NOT_IN_CART", userId, productId);
                    return new NotFoundException("San pham " + productId + " khong co trong gio");
                });
        int oldQuantity = item.getQuantity();
        item.changeQuantity(quantity);
        log.info("action=CART_UPDATE_SUCCESS userId={} productId={} oldQuantity={} newQuantity={}",
                userId, productId, oldQuantity, quantity);
    }

    @Override
    @Transactional
    public void remove(String userId, UUID productId) {
        cartItemRepository.deleteByUserIdAndProductId(userId, productId);
        log.info("action=CART_REMOVE_SUCCESS userId={} productId={}", userId, productId);
    }

    @Override
    @Transactional
    public void clear(String userId) {
        cartItemRepository.deleteByUserId(userId);
        log.info("action=CART_CLEAR_SUCCESS userId={}", userId);
    }

    private Map<UUID, ProductInfo> loadProducts(List<CartItem> items) {
        List<UUID> ids = items.stream().map(CartItem::getProductId).toList();
        log.debug("action=PRODUCT_CLIENT_CALL target=product-service productIds={}", ids);
        return productClient.findByIds(ids).stream().collect(Collectors.toMap(ProductInfo::getId, Function.identity()));
    }

    private CartLineResponse toLine(CartItem item, ProductInfo product) {
        boolean available = product != null && product.isActive();
        BigDecimal price = available ? product.getPrice() : BigDecimal.ZERO;
        return CartLineResponse.builder()
                .productId(item.getProductId())
                .productName(product != null ? product.getName() : "(san pham khong ton tai)")
                .unitPrice(price)
                .quantity(item.getQuantity())
                .lineTotal(price.multiply(BigDecimal.valueOf(item.getQuantity())))
                .available(available)
                .build();
    }
}
