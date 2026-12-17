package com.microshop.order.controller;

import com.microshop.order.dto.OrderResponse;
import com.microshop.order.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * User lay tu JWT do auth-service ky: sub = userId, preferred_username = username.
 * <pre>
 * POST /api/orders                  dat hang tu gio -> 201 Created + Location
 * GET  /api/orders                  don cua toi
 * GET  /api/orders/{id}             chi tiet (dung de polling trang thai thanh toan)
 * POST /api/orders/{id}/payment     thanh toan -> 202 Accepted (xu ly bat dong bo qua Kafka)
 * </pre>
 */
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
@Tag(name = "Orders", description = "Dat hang, xem don va thanh toan (user lay tu JWT)")
public class OrderController {

    private final OrderService orderService;

    @PostMapping
    @Operation(summary = "Dat hang tu gio hang hien tai")
    @ApiResponse(responseCode = "201", description = "Da tao don, header Location tro toi don moi")
    @ApiResponse(responseCode = "422", description = "Gio trong hoac co san pham ngung ban")
    public ResponseEntity<OrderResponse> checkout(@AuthenticationPrincipal Jwt jwt) {
        OrderResponse order = orderService.checkout(jwt.getSubject(), jwt.getClaimAsString("preferred_username"));
        return ResponseEntity.created(URI.create("/api/orders/" + order.getId())).body(order);
    }

    @GetMapping
    @Operation(summary = "50 don gan nhat cua toi")
    public List<OrderResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        return orderService.findMine(jwt.getSubject());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiet don (don cua nguoi khac -> 404, khong lo la don do ton tai)")
    public OrderResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return orderService.getMine(id, jwt.getSubject());
    }

    @PostMapping("/{id}/payment")
    @Operation(summary = "Thanh toan don", description = "Gui PaymentRequested qua Kafka. Ket qua (PAID / PAYMENT_FAILED) "
            + "tra ve bat dong bo: polling GET /api/orders/{id}.")
    @ApiResponse(responseCode = "202", description = "Da gui yeu cau, don chuyen sang PAYMENT_PROCESSING")
    @ApiResponse(responseCode = "404", description = "Khong co don nay")
    @ApiResponse(responseCode = "409", description = "Don dang o trang thai khong the thanh toan (vd: da PAID)")
    public ResponseEntity<OrderResponse> pay(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.accepted().body(orderService.requestPayment(id, jwt.getSubject()));
    }
}
