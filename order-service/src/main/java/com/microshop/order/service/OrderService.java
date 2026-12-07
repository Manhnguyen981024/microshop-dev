package com.microshop.order.service;

import com.microshop.order.dto.OrderResponse;

import java.util.List;
import java.util.UUID;

public interface OrderService {

    /**
     * Tao don tu gio hang: lay gia moi nhat tu product-service, chup lai vao order_item, xoa gio.
     * @throws com.microshop.order.exception.InvalidRequestException gio trong hoac co san pham ngung ban
     */
    OrderResponse checkout(String userId, String username);

    /** 50 don gan nhat cua user. */
    List<OrderResponse> findMine(String userId);

    /** @throws com.microshop.order.exception.NotFoundException khong co hoac la don cua nguoi khac */
    OrderResponse getMine(UUID orderId, String userId);

    /** 100 don gan nhat cua moi user (trang quan tri). */
    List<OrderResponse> findAll();
}
