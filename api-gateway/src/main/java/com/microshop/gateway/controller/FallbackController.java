package com.microshop.gateway.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dich den cua filter CircuitBreaker (fallbackUri: forward:/fallback/{service}).
 * Service chet / cham / circuit dang OPEN -> tra 503 ProblemDetail ngay thay vi de client cho.
 */
@Slf4j
@RestController
public class FallbackController {

    @RequestMapping("/fallback/{service}")
    ResponseEntity<ProblemDetail> fallback(@PathVariable String service) {
        log.warn("action=GATEWAY_FALLBACK targetService={} status=503 reason=CIRCUIT_BREAKER_OR_TIMEOUT", service);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                service + " tạm thời không phản hồi, vui lòng thử lại sau.");
        problem.setTitle("Service Unavailable");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(problem);
    }
}
