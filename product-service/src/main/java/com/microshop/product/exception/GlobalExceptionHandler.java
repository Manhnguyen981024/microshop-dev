package com.microshop.product.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Doi exception nghiep vu thanh HTTP status. Moi loi tra ve dang RFC 9457 Problem Details:
 * <pre>{"type":"about:blank","title":"Not Found","status":404,"detail":"Product ... not found","instance":"/api/products/..."}</pre>
 * Loi validate (@Valid) da duoc ResponseEntityExceptionHandler xu ly san -> 400.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(ProductNotFoundException.class)
    ProblemDetail notFound(ProductNotFoundException ex) {
        log.warn("action=HTTP_ERROR status=404 error=\"{}\"", ex.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(DuplicateSkuException.class)
    ProblemDetail duplicate(DuplicateSkuException ex) {
        log.warn("action=HTTP_ERROR status=409 error=\"{}\"", ex.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    }
}
