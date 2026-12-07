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
            return CartResponse.builder().items(List.of()).total(BigDecimal.ZERO).build();
        }
        Map<UUID, ProductInfo> products = loadProducts(items);
        List<CartLineResponse> lines = items.stream().map(item -> toLine(item, products.get(item.getProductId()))).toList();
        BigDecimal total = lines.stream().map(CartLineResponse::getLineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        return CartResponse.builder().items(lines).total(total).build();
    }

    @Override
    @Transactional
    public void add(String userId, UUID productId, int quantity) {
        ProductInfo product = productClient.findByIds(List.of(productId)).stream().findFirst()
                .filter(ProductInfo::isActive)
                .orElseThrow(() -> new InvalidRequestException("San pham " + productId + " khong ton tai hoac ngung ban"));
        cartItemRepository.findByUserIdAndProductId(userId, product.getId())
                .ifPresentOrElse(item -> item.increase(quantity),
                        () -> cartItemRepository.save(new CartItem(userId, product.getId(), quantity)));
        log.info("User {} add {} x{} to cart", userId, productId, quantity);
    }

    @Override
    @Transactional
    public void updateQuantity(String userId, UUID productId, int quantity) {
        CartItem item = cartItemRepository.findByUserIdAndProductId(userId, productId)
                .orElseThrow(() -> new NotFoundException("San pham " + productId + " khong co trong gio"));
        item.changeQuantity(quantity);
    }

    @Override
    @Transactional
    public void remove(String userId, UUID productId) {
        cartItemRepository.deleteByUserIdAndProductId(userId, productId);
    }

    @Override
    @Transactional
    public void clear(String userId) {
        cartItemRepository.deleteByUserId(userId);
    }

    private Map<UUID, ProductInfo> loadProducts(List<CartItem> items) {
        List<UUID> ids = items.stream().map(CartItem::getProductId).toList();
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
