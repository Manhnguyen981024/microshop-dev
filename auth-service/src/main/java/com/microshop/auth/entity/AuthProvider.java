package com.microshop.auth.entity;

/** Nguon dang nhap cua user. */
public enum AuthProvider {
    /** Tai khoan username/password luu o auth-service (tai khoan demo). */
    LOCAL,
    /** Dang nhap qua GitHub (federated login). */
    GITHUB
}
