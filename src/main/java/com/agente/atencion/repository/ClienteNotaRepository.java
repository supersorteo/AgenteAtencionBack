package com.agente.atencion.repository;

import com.agente.atencion.entity.ClienteNota;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ClienteNotaRepository extends JpaRepository<ClienteNota, Long> {
    Optional<ClienteNota> findByTenantIdAndNombre(String tenantId, String nombre);
    void deleteByTenantId(String tenantId);
}
