package com.microshop.auth.service;

import com.nimbusds.jose.jwk.RSAKey;

/** Quan ly khoa RSA dung de ky JWT. */
public interface SigningKeyService {

    /** Lay khoa moi nhat trong DB; lan dau chay thi sinh khoa RSA 2048-bit moi va luu lai. */
    RSAKey getOrCreateSigningKey();
}
