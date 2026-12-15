package com.agente.atencion.service.google;

import com.agente.atencion.entity.EstadoTarea;
import com.agente.atencion.entity.TareaCalendario;
import com.agente.atencion.entity.Turno;
import com.agente.atencion.repository.GoogleConexionRepository;
import com.agente.atencion.repository.TareaCalendarioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class CalendarioService {

    private final TareaCalendarioRepository tareas;
    private final GoogleConexionRepository conexiones;

    public CalendarioService(TareaCalendarioRepository tareas, GoogleConexionRepository conexiones) {
        this.tareas = tareas;
        this.conexiones = conexiones;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void anotarCreacion(Turno turno) {
        if (!conexiones.existsById(turno.getTenantId())) return;
        TareaCalendario tarea = new TareaCalendario();
        tarea.setTurnoId(turno.getId());
        tarea.setTenantId(turno.getTenantId());
        // Se fija al anotar para que todos los reintentos usen el mismo evento (Google solo admite a-v y 0-9)
        tarea.setEventoId("corteo" + UUID.randomUUID().toString().replace("-", ""));
        tarea.setEstado(EstadoTarea.PENDIENTE);
        tarea.setCreadoAt(LocalDateTime.now());
        tarea.setProximoIntentoAt(tarea.getCreadoAt());
        tareas.save(tarea);
    }
}
