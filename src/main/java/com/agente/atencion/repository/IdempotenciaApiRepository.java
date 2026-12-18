package com.agente.atencion.repository;

import com.agente.atencion.entity.IdempotenciaApi;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface IdempotenciaApiRepository extends JpaRepository<IdempotenciaApi, Long> {
    Optional<IdempotenciaApi> findByApiKeyIdAndClave(Long apiKeyId, String clave);

    boolean existsByApiKeyIdAndTurnoId(Long apiKeyId, Long turnoId);
}
