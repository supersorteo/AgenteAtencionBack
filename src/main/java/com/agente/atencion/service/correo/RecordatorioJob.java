package com.agente.atencion.service.correo;

import com.agente.atencion.entity.Turno;
import com.agente.atencion.repository.TurnoRepository;
import com.agente.atencion.service.CorreoService;
import com.agente.atencion.service.TenantClockService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

@Component
@ConditionalOnProperty(name = "app.correo.enabled", havingValue = "true")
public class RecordatorioJob {

    private static final Logger log = LoggerFactory.getLogger(RecordatorioJob.class);
    static final Duration ANTICIPACION = Duration.ofHours(24);

    private final TurnoRepository turnos;
    private final TenantClockService relojes;
    private final CorreoService correos;
    private final Clock reloj;

    @Autowired
    public RecordatorioJob(TurnoRepository turnos, TenantClockService relojes, CorreoService correos) {
        this(turnos, relojes, correos, Clock.systemUTC());
    }

    RecordatorioJob(TurnoRepository turnos, TenantClockService relojes, CorreoService correos, Clock reloj) {
        this.turnos = turnos;
        this.relojes = relojes;
        this.correos = correos;
        this.reloj = reloj;
    }

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT15M")
    public void encolarRecordatorios() {
        LocalDate hoy = LocalDate.now(reloj);
        // Un día de margen a cada lado: la fecha del turno está en la zona del negocio, no en UTC
        for (Turno turno : turnos.findByFechaBetweenAndEstadoAndEmailIsNotNull(
                hoy.minusDays(1), hoy.plusDays(2), "RESERVADO")) {
            try {
                if (toca(turno)) correos.encolarRecordatorio(turno.getId(), turno.getEmail());
            } catch (RuntimeException e) {
                log.warn("No se pudo preparar el recordatorio del turno {}: {}", turno.getId(), e.getMessage());
            }
        }
    }

    private boolean toca(Turno turno) {
        Instant inicio = turno.getFecha().atTime(LocalTime.parse(turno.getHora()))
            .atZone(relojes.clockFor(turno.getTenantId()).getZone()).toInstant();
        Instant ahora = reloj.instant();
        Instant aviso = inicio.minus(ANTICIPACION);
        // Quien reservó con menos de 24 h ya recibió la confirmación hace poco
        return inicio.isAfter(ahora) && !aviso.isAfter(ahora)
            && turno.getCreadoEn().atZone(ZoneId.systemDefault()).toInstant().isBefore(aviso);
    }
}
