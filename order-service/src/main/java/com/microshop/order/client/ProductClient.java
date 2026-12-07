package com.microshop.order.client;

import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

import java.util.List;
import java.util.UUID;

/**
 * Goi product-service bang REST (dong bo). Chi khai bao interface, Spring tu sinh code goi HTTP
 * (giong Feign nhung co san trong Spring Framework). Xem config/ProductClientConfig.
 */
@HttpExchange("/internal/products")
public interface ProductClient {

    /** GET /internal/products?ids=a,b,c : lay nhieu san pham trong 1 request. */
    @GetExchange
    List<ProductInfo> findByIds(@RequestParam List<UUID> ids);
}
