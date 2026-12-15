package com.agente.atencion.service.google;

import com.agente.atencion.entity.AccionCalendario;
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
        // Se fija al anotar para que todos los reintentos usen el mismo evento (Google solo admite a-v y 0-9)
        String eventoId = "corteo" + UUID.randomUUID().toString().replace("-", "");
        anotar(AccionCalendario.CREAR, turno.getId(), turno.getTenantId(), eventoId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void anotarActualizacion(Long turnoId) {
        TareaCalendario creacion = tareas.findByTurnoIdAndAccion(turnoId, AccionCalendario.CREAR).orElse(null);
        if (creacion == null || creacion.getEstado() == EstadoTarea.CANCELADA
                || creacion.getEstado() == EstadoTarea.FALLIDA) return;
        // Hay una sola fila por turno y acción: un segundo cambio la vuelve a dejar pendiente
        TareaCalendario tarea = tareas.findByTurnoIdAndAccion(turnoId, AccionCalendario.ACTUALIZAR)
            .orElseGet(TareaCalendario::new);
        pendiente(tarea, AccionCalendario.ACTUALIZAR, turnoId, creacion.getTenantId(), creacion.getEventoId());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void anotarBorrado(Long turnoId) {
        TareaCalendario creacion = tareas.findByTurnoIdAndAccion(turnoId, AccionCalendario.CREAR).orElse(null);
        if (creacion == null || tareas.findByTurnoIdAndAccion(turnoId, AccionCalendario.BORRAR).isPresent()) return;
        if (creacion.getEstado() == EstadoTarea.PENDIENTE) {
            creacion.setEstado(EstadoTarea.CANCELADA);
            tareas.save(creacion);
        }
        // Aunque figure pendiente, Google pudo haberlo creado y perderse la respuesta: se pide borrarlo igual
        anotar(AccionCalendario.BORRAR, turnoId, creacion.getTenantId(), creacion.getEventoId());
    }

    private void anotar(AccionCalendario accion, Long turnoId, String tenantId, String eventoId) {
        pendiente(new TareaCalendario(), accion, turnoId, tenantId, eventoId);
    }

    private void pendiente(TareaCalendario tarea, AccionCalendario accion, Long turnoId, String tenantId, String eventoId) {
        tarea.setIntentos(0);
        tarea.setError(null);
        tarea.setAccion(accion);
        tarea.setTurnoId(turnoId);
        tarea.setTenantId(tenantId);
        tarea.setEventoId(eventoId);
        tarea.setEstado(EstadoTarea.PENDIENTE);
        tarea.setCreadoAt(LocalDateTime.now());
        tarea.setProximoIntentoAt(tarea.getCreadoAt());
        tareas.save(tarea);
    }
}
