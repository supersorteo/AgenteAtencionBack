package com.agente.atencion.repository;

import com.agente.atencion.entity.AccionCalendario;
import com.agente.atencion.entity.EstadoTarea;
import com.agente.atencion.entity.TareaCalendario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface TareaCalendarioRepository extends JpaRepository<TareaCalendario, Long> {
    Optional<TareaCalendario> findByTurnoIdAndAccion(Long turnoId, AccionCalendario accion);

    List<TareaCalendario> findTop20ByEstadoAndProximoIntentoAtLessThanEqualOrderByProximoIntentoAt(
        EstadoTarea estado, LocalDateTime hasta);
}
