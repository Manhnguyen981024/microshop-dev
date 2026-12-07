package com.microshop.order.controller;

import com.microshop.order.dto.OrderResponse;
import com.microshop.order.service.OrderService;
import com.microshop.order.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * <pre>
 * POST /api/orders                  dat hang tu gio -> 201 Created + Location
 * GET  /api/orders                  don cua toi
 * GET  /api/orders/{id}             chi tiet 1 don
 * POST /api/orders/{id}/payment     thanh toan (GIA LAP: tra text thanh cong)
 * </pre>
 */
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
@Tag(name = "Orders", description = "Dat hang va xem don (user lay tu header X-User-Id)")
public class OrderController {

    private final OrderService orderService;
    private final PaymentService paymentService;

    @PostMapping
    @Operation(summary = "Dat hang tu gio hang hien tai")
    @ApiResponse(responseCode = "201", description = "Da tao don, header Location tro toi don moi")
    @ApiResponse(responseCode = "422", description = "Gio trong hoac co san pham ngung ban")
    public ResponseEntity<OrderResponse> checkout(
            @Parameter(example = "user-1") @RequestHeader(UserHeaders.USER_ID) String userId,
            @Parameter(example = "Nguyen Van A", description = "Khong truyen thi dung X-User-Id")
            @RequestHeader(value = UserHeaders.USERNAME, required = false) String username) {
        OrderResponse order = orderService.checkout(userId, username != null && !username.isBlank() ? username : userId);
        return ResponseEntity.created(URI.create("/api/orders/" + order.getId())).body(order);
    }

    @GetMapping
    @Operation(summary = "50 don gan nhat cua toi")
    public List<OrderResponse> mine(@Parameter(example = "user-1") @RequestHeader(UserHeaders.USER_ID) String userId) {
        return orderService.findMine(userId);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiet don (don cua nguoi khac -> 404)")
    public OrderResponse get(@Parameter(example = "user-1") @RequestHeader(UserHeaders.USER_ID) String userId,
                             @PathVariable UUID id) {
        return orderService.getMine(id, userId);
    }

    @PostMapping("/{id}/payment")
    @Operation(summary = "Thanh toan don (GIA LAP)", description = "Chua implement: chi tra ve text thanh cong, khong doi trang thai don.")
    @ApiResponse(responseCode = "200", description = "Thanh toan thanh cong (text/plain)")
    @ApiResponse(responseCode = "404", description = "Khong co don nay")
    public ResponseEntity<String> pay(@Parameter(example = "user-1") @RequestHeader(UserHeaders.USER_ID) String userId,
                                      @PathVariable UUID id) {
        return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body(paymentService.pay(id, userId));
    }
}
