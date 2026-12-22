package com.microshop.auth.service.impl;

import com.microshop.auth.entity.SigningKey;
import com.microshop.auth.repository.SigningKeyRepository;
import com.microshop.auth.service.SigningKeyService;
import com.nimbusds.jose.jwk.RSAKey;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/**
 * Neu sinh khoa ngau nhien moi lan khoi dong (nhu nhieu vi du tren mang) thi restart auth-service
 * se lam MOI token dang luu hanh bi tu choi o tat ca service. O day khoa duoc luu lai trong DB.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SigningKeyServiceImpl implements SigningKeyService {

    private final SigningKeyRepository signingKeyRepository;

    @Override
    @Transactional
    public RSAKey getOrCreateSigningKey() {
        return signingKeyRepository.findFirstByOrderByCreatedAtDesc()
                .map(key -> {
                    log.info("action=SIGNING_KEY_LOADED kid={} createdAt={}", key.getKid(), key.getCreatedAt());
                    return toRsaKey(key);
                })
                .orElseGet(this::createAndStore);
    }

    private RSAKey createAndStore() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            String kid = UUID.randomUUID().toString();
            signingKeyRepository.save(new SigningKey(kid,
                    Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()),    // X.509
                    Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()),   // PKCS#8
                    Instant.now()));
            log.info("action=SIGNING_KEY_GENERATED kid={} algorithm=RSA keySize=2048", kid);
            return new RSAKey.Builder((RSAPublicKey) pair.getPublic()).privateKey(pair.getPrivate()).keyID(kid).build();
        } catch (Exception e) {
            log.error("action=SIGNING_KEY_GENERATE_FAILED error=\"{}\"", e.getMessage(), e);
            throw new IllegalStateException("Cannot generate RSA key", e);
        }
    }

    private static RSAKey toRsaKey(SigningKey key) {
        try {
            KeyFactory factory = KeyFactory.getInstance("RSA");
            var pub = (RSAPublicKey) factory.generatePublic(
                    new X509EncodedKeySpec(Base64.getDecoder().decode(key.getPublicKey())));
            var priv = (RSAPrivateKey) factory.generatePrivate(
                    new PKCS8EncodedKeySpec(Base64.getDecoder().decode(key.getPrivateKey())));
            return new RSAKey.Builder(pub).privateKey(priv).keyID(key.getKid()).build();
        } catch (Exception e) {
            throw new IllegalStateException("Cannot load RSA key " + key.getKid(), e);
        }
    }
}
