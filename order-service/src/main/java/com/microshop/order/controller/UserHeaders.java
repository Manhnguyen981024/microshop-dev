package com.microshop.order.controller;

/**
 * TAM THOI (chua co xac thuc): client tu khai bao minh la ai qua header.
 * Khi gan JWT: thay bang @AuthenticationPrincipal Jwt jwt -> jwt.getSubject(), "preferred_username".
 * Luc do user lay tu token da duoc ky, khong the gia mao nhu header.
 */
public final class UserHeaders {

    public static final String USER_ID = "X-User-Id";
    public static final String USERNAME = "X-Username";

    private UserHeaders() {
    }
}
