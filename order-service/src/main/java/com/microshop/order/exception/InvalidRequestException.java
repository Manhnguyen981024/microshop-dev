package com.microshop.order.exception;

/** -> 422: request dung dinh dang nhung vi pham nghiep vu (vd: gio hang trong, san pham ngung ban). */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
