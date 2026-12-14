package com.agente.atencion.service.correo;

import com.agente.atencion.entity.Turno;
import com.agente.atencion.repository.TurnoRepository;
import com.agente.atencion.service.CorreoService;
import com.agente.atencion.service.TenantClockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecordatorioJobTest {

    // 12:00 UTC son las 09:00 en Montevideo
    private static final Instant AHORA = Instant.parse("2026-12-14T12:00:00Z");
    private static final ZoneId MONTEVIDEO = ZoneId.of("America/Montevideo");

    @Mock TurnoRepository turnos;
    @Mock TenantClockService relojes;
    @Mock CorreoService correos;

    private RecordatorioJob job;

    @BeforeEach
    void preparar() {
        job = new RecordatorioJob(turnos, relojes, correos, Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    @Test
    void turnoDentroDeLas24Horas_seRecuerda() {
        hay(turno(1L, "2026-12-15T08:00", 72));

        job.encolarRecordatorios();

        verify(correos).encolarRecordatorio(1L, "a@correo.com");
    }

    @Test
    void usaLaZonaDelNegocio_noLaDelServidor() {
        // En UTC ya habría pasado; en Montevideo faltan 30 minutos
        hay(turno(1L, "2026-12-14T09:30", 72));

        job.encolarRecordatorios();

        verify(correos).encolarRecordatorio(1L, "a@correo.com");
    }

    @Test
    void turnoLejanoPasadoOReservadoConPocaAnticipacion_noSeRecuerda() {
        hay(turno(1L, "2026-12-16T10:00", 72),
            turno(2L, "2026-12-14T08:00", 72),
            turno(3L, "2026-12-14T15:00", 2));

        job.encolarRecordatorios();

        verifyNoInteractions(correos);
    }

    @Test
    void unFalloNoFrenaALosDemas() {
        hay(turno(1L, "2026-12-14T15:00", 72), turno(2L, "2026-12-14T16:00", 72));
        doThrow(new IllegalStateException("base ocupada")).when(correos).encolarRecordatorio(1L, "a@correo.com");

        job.encolarRecordatorios();

        verify(correos).encolarRecordatorio(2L, "a@correo.com");
    }

    private void hay(Turno... encontrados) {
        when(relojes.clockFor(anyString())).thenReturn(Clock.system(MONTEVIDEO));
        when(turnos.findByFechaBetweenAndEstadoAndEmailIsNotNull(any(), any(), anyString()))
            .thenReturn(List.of(encontrados));
    }

    private Turno turno(Long id, String cuando, int horasDeAnticipacion) {
        LocalDateTime local = LocalDateTime.parse(cuando);
        Turno turno = new Turno();
        turno.setId(id);
        turno.setTenantId("sur");
        turno.setEmail("a@correo.com");
        turno.setFecha(local.toLocalDate());
        turno.setHora(local.toLocalTime().toString());
        turno.setCreadoEn(LocalDateTime.ofInstant(
            local.atZone(MONTEVIDEO).toInstant().minusSeconds(horasDeAnticipacion * 3600L), ZoneId.systemDefault()));
        return turno;
    }
}
