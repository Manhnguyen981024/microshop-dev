package com.microshop.product.controller;

import com.microshop.product.dto.ProductResponse;
import com.microshop.product.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * API NOI BO cho service khac (order-service) goi truc tiep, khong di qua gateway.
 * Tam thoi chua co xac thuc: ai goi duoc service cung goi duoc API nay.
 */
@RestController
@RequestMapping("/internal/products")
@RequiredArgsConstructor
@Tag(name = "Internal", description = "API noi bo giua cac service")
public class InternalProductController {

    private final ProductService productService;

    /** Lay nhieu san pham trong 1 request (tranh goi N lan qua mang). */
    @GetMapping
    @Operation(summary = "Lay nhieu san pham theo danh sach id")
    public List<ProductResponse> findByIds(@RequestParam List<UUID> ids) {
        return productService.getByIds(ids);
    }
}
