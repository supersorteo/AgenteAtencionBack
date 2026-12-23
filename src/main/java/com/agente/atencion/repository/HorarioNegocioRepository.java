package com.agente.atencion.repository;

import com.agente.atencion.entity.HorarioNegocio;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HorarioNegocioRepository extends JpaRepository<HorarioNegocio, Long> {
    List<HorarioNegocio> findByTenantId(String tenantId);
    Optional<HorarioNegocio> findByTenantIdAndDiaSemana(String tenantId, Integer diaSemana);
    void deleteByTenantId(String tenantId);
}
