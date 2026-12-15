package com.agente.atencion.service.google;

import com.agente.atencion.entity.AccionCalendario;
import com.agente.atencion.entity.Barbero;
import com.agente.atencion.entity.EstadoTarea;
import com.agente.atencion.entity.GoogleConexion;
import com.agente.atencion.entity.TareaCalendario;
import com.agente.atencion.entity.Turno;
import com.agente.atencion.repository.BarberoRepository;
import com.agente.atencion.repository.GoogleConexionRepository;
import com.agente.atencion.repository.TareaCalendarioRepository;
import com.agente.atencion.repository.TurnoRepository;
import com.agente.atencion.service.TenantClockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CalendarioJobTest {

    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 14, 12, 0);
    private static final ZoneId MONTEVIDEO = ZoneId.of("America/Montevideo");

    @Mock TareaCalendarioRepository tareas;
    @Mock TurnoRepository turnos;
    @Mock GoogleConexionRepository conexiones;
    @Mock GoogleOAuthClient oauth;
    @Mock GoogleCalendarClient calendario;
    @Mock TenantClockService relojes;
    @Mock BarberoRepository barberos;

    private final TokenCifrador cifrador = new TokenCifrador("clave-de-prueba");
    private CalendarioJob job;
    private TareaCalendario tarea;
    private Turno turno;
    private GoogleConexion conexion;

    @BeforeEach
    void preparar() {
        Clock reloj = Clock.fixed(Instant.parse("2026-12-14T12:00:00Z"), ZoneOffset.UTC);
        job = new CalendarioJob(tareas, turnos, conexiones, cifrador, oauth, calendario, relojes, barberos, reloj);

        tarea = new TareaCalendario();
        tarea.setTurnoId(7L);
        tarea.setTenantId("sur");
        tarea.setEventoId("corteoabc123");
        tarea.setAccion(AccionCalendario.CREAR);
        tarea.setEstado(EstadoTarea.PENDIENTE);
        turno = new Turno();
        turno.setServicio("Corte");
        turno.setPaciente("Juan");
        turno.setBarberoId(3L);
        Barbero pedro = new Barbero();
        pedro.setNombre("Pedro");
        lenient().when(barberos.findById(3L)).thenReturn(Optional.of(pedro));
        turno.setFecha(LocalDate.of(2026, 12, 20));
        turno.setHora("10:00");
        turno.setHoraFin("10:30");
        conexion = new GoogleConexion();
        conexion.setRefreshToken(cifrador.cifrar("r1"));

        when(tareas.findTop20ByEstadoAndProximoIntentoAtLessThanEqualOrderByProximoIntentoAt(
            eq(EstadoTarea.PENDIENTE), any())).thenReturn(List.of(tarea));
        lenient().when(turnos.findById(7L)).thenReturn(Optional.of(turno));
        lenient().when(conexiones.findById("sur")).thenReturn(Optional.of(conexion));
        lenient().when(oauth.renovar("r1")).thenReturn("a1");
        lenient().when(relojes.clockFor("sur")).thenReturn(Clock.system(MONTEVIDEO));
    }

    @Test
    void creaElEventoEnLaZonaDelNegocio() {
        job.procesarPendientes();

        verify(calendario).crear("a1", "corteoabc123", "Corte - Juan (con Pedro)",
            LocalDateTime.of(2026, 12, 20, 10, 0), LocalDateTime.of(2026, 12, 20, 10, 30), MONTEVIDEO);
        assertThat(tarea.getEstado()).isEqualTo(EstadoTarea.HECHA);
        verify(tareas).save(tarea);
    }

    @Test
    void conGoogleCaidoSeReprograma() {
        falla(new IllegalStateException("503"));

        job.procesarPendientes();

        assertThat(tarea.getEstado()).isEqualTo(EstadoTarea.PENDIENTE);
        assertThat(tarea.getIntentos()).isEqualTo(1);
        assertThat(tarea.getProximoIntentoAt()).isEqualTo(AHORA.plusMinutes(1));
    }

    @Test
    void alQuintoFalloSeAbandona() {
        tarea.setIntentos(4);
        falla(new IllegalStateException("503"));

        job.procesarPendientes();

        assertThat(tarea.getEstado()).isEqualTo(EstadoTarea.FALLIDA);
    }

    @Test
    void conElPermisoRevocadoSeDesconectaYNoSeReintenta() {
        when(oauth.renovar("r1")).thenThrow(new PermisoRevocadoException());

        job.procesarPendientes();

        verify(conexiones).delete(conexion);
        assertThat(tarea.getEstado()).isEqualTo(EstadoTarea.FALLIDA);
    }

    @Test
    void unTurnoCanceladoNoSeCreaEnElCalendario() {
        turno.setEstado("CANCELADO");

        job.procesarPendientes();

        verifyNoInteractions(calendario);
        assertThat(tarea.getEstado()).isEqualTo(EstadoTarea.CANCELADA);
    }

    @Test
    void siSeDesconectoLaCuentaSeCancela() {
        when(conexiones.findById("sur")).thenReturn(Optional.empty());

        job.procesarPendientes();

        verifyNoInteractions(calendario);
        assertThat(tarea.getEstado()).isEqualTo(EstadoTarea.CANCELADA);
    }

    @Test
    void borraElEventoAunqueElTurnoYaNoExista() {
        tarea.setAccion(AccionCalendario.BORRAR);
        lenient().when(turnos.findById(7L)).thenReturn(Optional.empty());

        job.procesarPendientes();

        verify(calendario).borrar("a1", "corteoabc123");
        assertThat(tarea.getEstado()).isEqualTo(EstadoTarea.HECHA);
    }

    @Test
    void unBorradoFallidoSeReintenta() {
        tarea.setAccion(AccionCalendario.BORRAR);
        doThrow(new IllegalStateException("503")).when(calendario).borrar("a1", "corteoabc123");

        job.procesarPendientes();

        assertThat(tarea.getEstado()).isEqualTo(EstadoTarea.PENDIENTE);
        assertThat(tarea.getIntentos()).isEqualTo(1);
    }

    @Test
    void alReasignarSoloCambiaElTituloConElBarberoActual() {
        tarea.setAccion(AccionCalendario.ACTUALIZAR);

        job.procesarPendientes();

        verify(calendario).actualizarTitulo("a1", "corteoabc123", "Corte - Juan (con Pedro)");
        assertThat(tarea.getEstado()).isEqualTo(EstadoTarea.HECHA);
    }

    private void falla(RuntimeException error) {
        doThrow(error).when(calendario).crear(any(), any(), any(), any(), any(), any());
    }
}
