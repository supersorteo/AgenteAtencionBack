package com.agente.atencion.repository;

import com.agente.atencion.entity.ApiKey;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ApiKeyRepository extends JpaRepository<ApiKey, Long> {
    Optional<ApiKey> findByKeyHash(String keyHash);

    List<ApiKey> findByTenantIdOrderByCreadaAtDesc(String tenantId);

    Optional<ApiKey> findByIdAndTenantId(Long id, String tenantId);

    long countByTenantIdAndActivaTrue(String tenantId);
}
