package com.microshop.payment.exception;

/** -> 422: request dung dinh dang nhung vi pham nghiep vu (vd: nap qua so tien toi da). */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
