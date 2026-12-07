package com.microshop.order.controller;

import com.microshop.order.dto.AddCartItemRequest;
import com.microshop.order.dto.CartResponse;
import com.microshop.order.dto.UpdateQuantityRequest;
import com.microshop.order.service.CartService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Gio hang cua user hien tai.
 * <pre>
 * GET    /api/cart                       xem gio
 * POST   /api/cart/items                 them {productId, quantity}
 * PUT    /api/cart/items/{productId}     doi so luong {quantity}
 * DELETE /api/cart/items/{productId}     bo 1 san pham
 * DELETE /api/cart                       xoa het
 * </pre>
 */
@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
@Tag(name = "Cart", description = "Gio hang (user lay tu header X-User-Id)")
public class CartController {

    private final CartService cartService;

    @GetMapping
    @Operation(summary = "Xem gio hang (ten, gia lay tu product-service)")
    public CartResponse view(@Parameter(example = "user-1") @RequestHeader(UserHeaders.USER_ID) String userId) {
        return cartService.view(userId);
    }

    @PostMapping("/items")
    @Operation(summary = "Them san pham vao gio (da co thi cong don so luong)")
    public CartResponse add(@Parameter(example = "user-1") @RequestHeader(UserHeaders.USER_ID) String userId,
                            @Valid @RequestBody AddCartItemRequest request) {
        cartService.add(userId, request.getProductId(), request.getQuantity());
        return cartService.view(userId);
    }

    @PutMapping("/items/{productId}")
    @Operation(summary = "Doi so luong 1 san pham trong gio")
    public CartResponse update(@Parameter(example = "user-1") @RequestHeader(UserHeaders.USER_ID) String userId,
                               @PathVariable UUID productId,
                               @Valid @RequestBody UpdateQuantityRequest request) {
        cartService.updateQuantity(userId, productId, request.getQuantity());
        return cartService.view(userId);
    }

    @DeleteMapping("/items/{productId}")
    @Operation(summary = "Bo 1 san pham khoi gio")
    public CartResponse remove(@Parameter(example = "user-1") @RequestHeader(UserHeaders.USER_ID) String userId,
                               @PathVariable UUID productId) {
        cartService.remove(userId, productId);
        return cartService.view(userId);
    }

    @DeleteMapping
    @Operation(summary = "Xoa het gio hang")
    public ResponseEntity<Void> clear(@Parameter(example = "user-1") @RequestHeader(UserHeaders.USER_ID) String userId) {
        cartService.clear(userId);
        return ResponseEntity.noContent().build();
    }
}
