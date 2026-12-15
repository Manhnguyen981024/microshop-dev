package com.microshop.auth.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Cap khoa RSA dung de KY JWT (bang signing_key). Luu trong DB de restart auth-service
 * khong lam vo hieu token dang luu hanh. Production: dung KMS / Vault va co key rotation.
 */
@Entity
@Table(name = "signing_key")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class SigningKey {

    /** Key ID: duoc ghi vao header "kid" cua JWT de resource server chon dung public key. */
    @Id
    private String kid;

    /** Public key, dinh dang X.509 (SubjectPublicKeyInfo) ma hoa Base64. */
    @Column(name = "public_key", nullable = false)
    private String publicKey;

    /** Private key, dinh dang PKCS#8 ma hoa Base64. */
    @Column(name = "private_key", nullable = false)
    private String privateKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
