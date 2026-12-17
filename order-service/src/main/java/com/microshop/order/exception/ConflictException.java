package com.microshop.order.exception;

/** -> 409: thao tac khong hop le voi trang thai hien tai (vd: thanh toan don da PAID). */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
