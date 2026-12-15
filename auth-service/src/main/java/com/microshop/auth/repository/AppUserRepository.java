package com.microshop.auth.repository;

import com.microshop.auth.entity.AppUser;
import com.microshop.auth.entity.AuthProvider;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByUsername(String username);

    /** Tim user theo tai khoan ben ngoai (vd: GitHub id), khong theo username vi username GitHub co the doi. */
    Optional<AppUser> findByProviderAndProviderUserId(AuthProvider provider, String providerUserId);

    boolean existsByUsername(String username);
}
