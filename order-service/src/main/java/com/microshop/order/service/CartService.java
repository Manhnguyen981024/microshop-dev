package com.microshop.order.service;

import com.microshop.order.dto.CartResponse;

import java.util.UUID;

/** Gio hang cua 1 user. Moi method nhan userId (tam thoi lay tu header X-User-Id). */
public interface CartService {

    /** Gio hang kem ten, gia moi nhat lay tu product-service. */
    CartResponse view(String userId);

    /**
     * Them san pham vao gio (da co thi cong don so luong).
     * @throws com.microshop.order.exception.InvalidRequestException san pham khong ton tai hoac ngung ban
     */
    void add(String userId, UUID productId, int quantity);

    /** @throws com.microshop.order.exception.NotFoundException san pham khong co trong gio */
    void updateQuantity(String userId, UUID productId, int quantity);

    void remove(String userId, UUID productId);

    void clear(String userId);
}
