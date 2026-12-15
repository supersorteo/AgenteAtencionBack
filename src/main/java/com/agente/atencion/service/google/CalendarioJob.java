package com.agente.atencion.service.google;

import com.agente.atencion.entity.AccionCalendario;
import com.agente.atencion.entity.EstadoTarea;
import com.agente.atencion.entity.GoogleConexion;
import com.agente.atencion.entity.TareaCalendario;
import com.agente.atencion.entity.Turno;
import com.agente.atencion.repository.BarberoRepository;
import com.agente.atencion.repository.GoogleConexionRepository;
import com.agente.atencion.repository.TareaCalendarioRepository;
import com.agente.atencion.repository.TurnoRepository;
import com.agente.atencion.service.TenantClockService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Component
public class CalendarioJob {

    private static final Logger log = LoggerFactory.getLogger(CalendarioJob.class);
    private static final List<Duration> ESPERAS = List.of(
        Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30), Duration.ofHours(2));

    private final TareaCalendarioRepository tareas;
    private final TurnoRepository turnos;
    private final GoogleConexionRepository conexiones;
    private final TokenCifrador cifrador;
    private final GoogleOAuthClient oauth;
    private final GoogleCalendarClient calendario;
    private final TenantClockService relojes;
    private final BarberoRepository barberos;
    private final Clock reloj;

    @Autowired
    public CalendarioJob(TareaCalendarioRepository tareas, TurnoRepository turnos, GoogleConexionRepository conexiones,
                         TokenCifrador cifrador, GoogleOAuthClient oauth, GoogleCalendarClient calendario,
                         TenantClockService relojes, BarberoRepository barberos) {
        this(tareas, turnos, conexiones, cifrador, oauth, calendario, relojes, barberos, Clock.systemDefaultZone());
    }

    CalendarioJob(TareaCalendarioRepository tareas, TurnoRepository turnos, GoogleConexionRepository conexiones,
                  TokenCifrador cifrador, GoogleOAuthClient oauth, GoogleCalendarClient calendario,
                  TenantClockService relojes, BarberoRepository barberos, Clock reloj) {
        this.tareas = tareas;
        this.turnos = turnos;
        this.conexiones = conexiones;
        this.cifrador = cifrador;
        this.oauth = oauth;
        this.calendario = calendario;
        this.relojes = relojes;
        this.barberos = barberos;
        this.reloj = reloj;
    }

    @Scheduled(initialDelayString = "PT30S", fixedDelayString = "PT1M")
    public void procesarPendientes() {
        for (TareaCalendario tarea : tareas.findTop20ByEstadoAndProximoIntentoAtLessThanEqualOrderByProximoIntentoAt(
                EstadoTarea.PENDIENTE, LocalDateTime.now(reloj))) {
            procesar(tarea);
        }
    }

    private void procesar(TareaCalendario tarea) {
        boolean borrar = tarea.getAccion() == AccionCalendario.BORRAR;
        Turno turno = borrar ? null : turnos.findById(tarea.getTurnoId()).orElse(null);
        GoogleConexion conexion = conexiones.findById(tarea.getTenantId()).orElse(null);
        boolean sinSentido = !borrar && (turno == null || "CANCELADO".equals(turno.getEstado()));
        if (conexion == null || sinSentido) {
            tarea.setEstado(EstadoTarea.CANCELADA);
        } else {
            ejecutar(tarea, turno, conexion);
        }
        tareas.save(tarea);
    }

    private void ejecutar(TareaCalendario tarea, Turno turno, GoogleConexion conexion) {
        try {
            String acceso = oauth.renovar(cifrador.descifrar(conexion.getRefreshToken()));
            switch (tarea.getAccion()) {
                case CREAR -> crear(acceso, tarea, turno);
                case ACTUALIZAR -> calendario.actualizarTitulo(acceso, tarea.getEventoId(), titulo(turno));
                case BORRAR -> calendario.borrar(acceso, tarea.getEventoId());
            }
            tarea.setEstado(EstadoTarea.HECHA);
            tarea.setError(null);
        } catch (PermisoRevocadoException e) {
            // Reintentar no sirve: se desconecta para que el panel vuelva a ofrecer "Conectar"
            conexiones.delete(conexion);
            tarea.setEstado(EstadoTarea.FALLIDA);
            tarea.setError(e.getMessage());
            log.warn("Google Calendar desconectado para {}: {}", tarea.getTenantId(), e.getMessage());
        } catch (RuntimeException e) {
            anotarFallo(tarea, e);
        }
    }

    private void crear(String acceso, TareaCalendario tarea, Turno turno) {
        LocalDateTime inicio = turno.getFecha().atTime(LocalTime.parse(turno.getHora()));
        LocalDateTime fin = turno.getFecha().atTime(LocalTime.parse(turno.getHoraFin()));
        if (!fin.isAfter(inicio)) fin = fin.plusDays(1);
        calendario.crear(acceso, tarea.getEventoId(), titulo(turno),
            inicio, fin, relojes.clockFor(tarea.getTenantId()).getZone());
    }

    private String titulo(Turno turno) {
        String base = turno.getServicio() + " - " + turno.getPaciente();
        return barberos.findById(turno.getBarberoId())
            .map(barbero -> base + " (con " + barbero.getNombre() + ")")
            .orElse(base);
    }

    private void anotarFallo(TareaCalendario tarea, RuntimeException e) {
        tarea.setIntentos(tarea.getIntentos() + 1);
        String error = String.valueOf(e.getMessage());
        tarea.setError(error.length() <= 500 ? error : error.substring(0, 500));
        if (tarea.getIntentos() > ESPERAS.size()) {
            tarea.setEstado(EstadoTarea.FALLIDA);
            log.warn("Evento del turno {} abandonado tras {} intentos", tarea.getTurnoId(), tarea.getIntentos());
        } else {
            tarea.setProximoIntentoAt(LocalDateTime.now(reloj).plus(ESPERAS.get(tarea.getIntentos() - 1)));
        }
    }
}
