package com.agente.atencion.repository;

import com.agente.atencion.entity.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    Optional<Usuario> findByUsername(String username);
    Optional<Usuario> findByUsernameAndActivoTrue(String username);
    List<Usuario> findByTenantIdAndActivoTrue(String tenantId);
    List<Usuario> findByRolAndActivoTrue(String rol);
    long countByRolAndActivoTrue(String rol);
    Optional<Usuario> findFirstByBarberoIdAndActivoTrue(Long barberoId);
    Optional<Usuario> findByBarberoId(Long barberoId);
    void deleteByTenantId(String tenantId);
}
