package com.microshop.order.controller;

import com.microshop.order.dto.OrderResponse;
import com.microshop.order.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Trang quan tri. Tam thoi ai cung goi duoc; khi co xac thuc se gioi han role ADMIN. */
@RestController
@RequestMapping("/api/admin/orders")
@RequiredArgsConstructor
@Tag(name = "Admin", description = "Quan tri don hang")
public class AdminOrderController {

    private final OrderService orderService;

    @GetMapping
    @Operation(summary = "100 don gan nhat cua moi user")
    public List<OrderResponse> all() {
        return orderService.findAll();
    }
}
