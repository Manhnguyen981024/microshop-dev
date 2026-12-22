package com.microshop.order.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.RestClientException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Doi exception thanh HTTP status, body dang RFC 9457 Problem Details.
 * Loi validate (@Valid) da duoc ResponseEntityExceptionHandler xu ly san -> 400.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail notFound(NotFoundException ex) {
        log.warn("action=HTTP_ERROR status=404 error=\"{}\"", ex.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(InvalidRequestException.class)
    ProblemDetail invalid(InvalidRequestException ex) {
        log.warn("action=HTTP_ERROR status=422 error=\"{}\"", ex.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, ex.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    ProblemDetail conflict(ConflictException ex) {
        log.warn("action=HTTP_ERROR status=409 error=\"{}\"", ex.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    }

    /** product-service chet, qua cham, hoac tra loi loi. */
    @ExceptionHandler(RestClientException.class)
    ProblemDetail downstream(RestClientException ex) {
        log.error("action=HTTP_ERROR status=503 target=product-service error=\"{}\"", ex.getMessage(), ex);
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "Khong goi duoc product-service, vui long thu lai sau.");
    }
}
