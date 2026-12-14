package com.agente.atencion.repository;

import com.agente.atencion.entity.Correo;
import com.agente.atencion.entity.EstadoCorreo;
import com.agente.atencion.entity.TipoCorreo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface CorreoRepository extends JpaRepository<Correo, Long> {
    boolean existsByTipoAndReferencia(TipoCorreo tipo, String referencia);
    long countByDestinatarioAndTipoAndCreadoAtAfter(String destinatario, TipoCorreo tipo, LocalDateTime desde);
    List<Correo> findTop20ByEstadoAndProximoIntentoAtLessThanEqualOrderByProximoIntentoAt(EstadoCorreo estado, LocalDateTime hasta);
}
