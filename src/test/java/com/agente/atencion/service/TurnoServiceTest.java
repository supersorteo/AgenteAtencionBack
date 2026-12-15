package com.agente.atencion.service;

import com.agente.atencion.dto.TurnoCrearRequest;
import com.agente.atencion.entity.Barbero;
import com.agente.atencion.entity.Tenant;
import com.agente.atencion.entity.Turno;
import com.agente.atencion.repository.BarberoRepository;
import com.agente.atencion.repository.TurnoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TurnoServiceTest {

    private static final String TENANT = "barberia-demo";
    private static final LocalDate FECHA = LocalDate.of(2026, 9, 23);

    @Mock TurnoRepository turnoRepository;
    @Mock BarberoRepository barberoRepository;
    @Mock DisponibilidadService disponibilidadService;
    @Mock TenantClockService tenantClockService;
    @Mock TenantConfigService tenantConfigService;
    @Mock DisponibilidadCache disponibilidadCache;
    @Mock CorreoService correoService;
    @Mock com.agente.atencion.service.google.CalendarioService calendarioService;
    @Mock AvisoTurnoService avisos;
    @InjectMocks TurnoService service;

    private TurnoCrearRequest request;

    @BeforeEach
    void setUp() {
        request = new TurnoCrearRequest(1L, "Corte", FECHA, "10:00", "Juan", "+59899111222", null);
    }

    private Tenant tenant(boolean activo) {
        Tenant t = new Tenant();
        t.setId(TENANT);
        t.setActivo(activo);
        return t;
    }

    private void relojFijo() {
        when(tenantClockService.clockFor(TENANT)).thenReturn(
            Clock.fixed(Instant.parse("2026-09-21T12:00:00Z"), ZoneId.of("America/Montevideo")));
    }

    private ResponseStatusException assertRechazo(HttpStatus esperado) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.crear(TENANT, request));
        assertEquals(esperado, ex.getStatusCode());
        verify(turnoRepository, never()).save(any());
        return ex;
    }

    @Test
    void conEmail_encolaLaConfirmacionEnMinusculas() {
        reservaValida("mi-barberia");

        service.crear("mi-barberia", conEmail(" Cliente@Correo.com "));

        verify(correoService).encolarConfirmacionTurno(7L, "cliente@correo.com");
    }

    @Test
    void alReservar_seAnotaElEventoDelCalendario() {
        reservaValida("mi-barberia");

        service.crear("mi-barberia", conEmail(""));

        verify(calendarioService).anotarCreacion(any());
    }

    @Test
    void alCancelar_seAnotaElBorradoDelEvento() {
        Turno turno = turnoExistente();
        when(turnoRepository.save(turno)).thenReturn(turno);

        service.actualizarEstado("mi-barberia", 7L, "CANCELADO", admin());

        verify(calendarioService).anotarBorrado(7L);
    }

    @Test
    void alCancelarElAdmin_seAvisaAlBarbero() {
        Turno turno = turnoExistente();
        when(turnoRepository.save(turno)).thenReturn(turno);

        service.actualizarEstado("mi-barberia", 7L, "CANCELADO", admin());

        verify(avisos).turnoCancelado(turno, false);
    }

    @Test
    void alCancelarElBarbero_seAvisaALaBarberia() {
        Turno turno = turnoExistente();
        turno.setBarberoId(3L);
        when(turnoRepository.save(turno)).thenReturn(turno);
        var barbero = org.mockito.Mockito.mock(com.agente.atencion.security.UsuarioAutenticado.class);
        when(barbero.rol()).thenReturn("BARBERO");
        when(barbero.barberoId()).thenReturn(3L);

        service.actualizarEstado("mi-barberia", 7L, "CANCELADO", barbero);

        verify(avisos).turnoCancelado(turno, true);
    }

    @Test
    void alCompletar_noSeAvisa() {
        Turno turno = turnoExistente();
        when(turnoRepository.save(turno)).thenReturn(turno);

        service.actualizarEstado("mi-barberia", 7L, "COMPLETADO", admin());

        verifyNoInteractions(avisos);
    }

    @Test
    void alReasignar_seAvisaAlBarberoNuevo() {
        Turno turno = turnoExistente();
        when(barberoRepository.bloquearParaReserva("mi-barberia", 2L)).thenReturn(Optional.of(new Barbero()));
        when(turnoRepository.save(turno)).thenReturn(turno);

        service.reasignar("mi-barberia", 7L, 2L);

        verify(avisos).turnoAsignado(turno);
    }

    @Test
    void alCompletar_elEventoSeConserva() {
        Turno turno = turnoExistente();
        when(turnoRepository.save(turno)).thenReturn(turno);

        service.actualizarEstado("mi-barberia", 7L, "COMPLETADO", admin());

        verifyNoInteractions(calendarioService);
    }

    @Test
    void alEliminar_seAnotaElBorradoDelEvento() {
        turnoExistente();

        service.eliminar("mi-barberia", 7L);

        verify(calendarioService).anotarBorrado(7L);
    }

    @Test
    void alReasignar_seAnotaLaActualizacionDelEvento() {
        Turno turno = turnoExistente();
        when(barberoRepository.bloquearParaReserva("mi-barberia", 2L)).thenReturn(Optional.of(new Barbero()));
        when(turnoRepository.save(turno)).thenReturn(turno);

        service.reasignar("mi-barberia", 7L, 2L);

        verify(calendarioService).anotarActualizacion(7L);
    }

    private Turno turnoExistente() {
        Turno turno = new Turno();
        turno.setId(7L);
        turno.setTenantId("mi-barberia");
        when(turnoRepository.findById(7L)).thenReturn(Optional.of(turno));
        return turno;
    }

    private com.agente.atencion.security.UsuarioAutenticado admin() {
        var admin = org.mockito.Mockito.mock(com.agente.atencion.security.UsuarioAutenticado.class);
        when(admin.rol()).thenReturn("ADMIN");
        when(admin.tenantId()).thenReturn("mi-barberia");
        return admin;
    }

    @Test
    void sinEmail_noEncola() {
        reservaValida("mi-barberia");

        service.crear("mi-barberia", conEmail("   "));

        verifyNoInteractions(correoService);
    }

    @Test
    void laBarberiaDemo_noEnviaCorreos() {
        reservaValida(TENANT);

        service.crear(TENANT, conEmail("cliente@correo.com"));

        verifyNoInteractions(correoService);
    }

    private TurnoCrearRequest conEmail(String email) {
        return new TurnoCrearRequest(1L, "Corte", FECHA, "10:00", "Juan", "+59899111222", email);
    }

    private void reservaValida(String tenantId) {
        Tenant t = tenant(true);
        t.setId(tenantId);
        when(tenantConfigService.getTenant(tenantId)).thenReturn(t);
        when(tenantClockService.clockFor(tenantId)).thenReturn(
            Clock.fixed(Instant.parse("2026-09-21T12:00:00Z"), ZoneId.of("America/Montevideo")));
        when(barberoRepository.bloquearParaReserva(tenantId, 1L)).thenReturn(Optional.of(new Barbero()));
        when(disponibilidadService.buscarDuracion(tenantId, "Corte")).thenReturn(OptionalInt.of(30));
        when(disponibilidadService.slotValido(tenantId, 1L, FECHA, "10:00", 30)).thenReturn(true);
        when(disponibilidadService.calcularHoraFin("10:00", 30)).thenReturn("10:30");
        when(disponibilidadService.validar(1L, FECHA, "10:00", "10:30")).thenReturn(true);
        when(turnoRepository.saveAndFlush(any())).thenAnswer(llamada -> {
            Turno turno = llamada.getArgument(0);
            turno.setId(7L);
            return turno;
        });
    }

    @Test
    void tenantInexistente_404() {
        when(tenantConfigService.getTenant(TENANT)).thenReturn(null);
        assertRechazo(HttpStatus.NOT_FOUND);
    }

    @Test
    void tenantInactivo_403() {
        when(tenantConfigService.getTenant(TENANT)).thenReturn(tenant(false));
        assertRechazo(HttpStatus.FORBIDDEN);
    }

    @Test
    void fechaPasada_400() {
        when(tenantConfigService.getTenant(TENANT)).thenReturn(tenant(true));
        when(tenantClockService.clockFor(TENANT)).thenReturn(
            Clock.fixed(Instant.parse("2026-10-01T12:00:00Z"), ZoneId.of("America/Montevideo")));
        assertRechazo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void barberoDeOtroNegocio_400() {
        when(tenantConfigService.getTenant(TENANT)).thenReturn(tenant(true));
        relojFijo();
        when(barberoRepository.bloquearParaReserva(TENANT, 1L)).thenReturn(Optional.empty());
        assertRechazo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void servicioInexistente_400() {
        when(tenantConfigService.getTenant(TENANT)).thenReturn(tenant(true));
        relojFijo();
        when(barberoRepository.bloquearParaReserva(TENANT, 1L)).thenReturn(Optional.of(new Barbero()));
        when(disponibilidadService.buscarDuracion(TENANT, "Corte")).thenReturn(OptionalInt.empty());
        assertRechazo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void horaFueraDeHorarioOGrilla_400() {
        when(tenantConfigService.getTenant(TENANT)).thenReturn(tenant(true));
        relojFijo();
        when(barberoRepository.bloquearParaReserva(TENANT, 1L)).thenReturn(Optional.of(new Barbero()));
        when(disponibilidadService.buscarDuracion(TENANT, "Corte")).thenReturn(OptionalInt.of(30));
        when(disponibilidadService.slotValido(TENANT, 1L, FECHA, "10:00", 30)).thenReturn(false);
        assertRechazo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void slotOcupado_409() {
        when(tenantConfigService.getTenant(TENANT)).thenReturn(tenant(true));
        relojFijo();
        when(barberoRepository.bloquearParaReserva(TENANT, 1L)).thenReturn(Optional.of(new Barbero()));
        when(disponibilidadService.buscarDuracion(TENANT, "Corte")).thenReturn(OptionalInt.of(30));
        when(disponibilidadService.slotValido(TENANT, 1L, FECHA, "10:00", 30)).thenReturn(true);
        when(disponibilidadService.calcularHoraFin("10:00", 30)).thenReturn("10:30");
        when(disponibilidadService.validar(1L, FECHA, "10:00", "10:30")).thenReturn(false);
        assertRechazo(HttpStatus.CONFLICT);
    }

    @Test
    void restriccionUnicaDeLaBase_respondeConflictoYNoVaciaLaCache() {
        when(tenantConfigService.getTenant(TENANT)).thenReturn(tenant(true));
        relojFijo();
        when(barberoRepository.bloquearParaReserva(TENANT, 1L)).thenReturn(Optional.of(new Barbero()));
        when(disponibilidadService.buscarDuracion(TENANT, "Corte")).thenReturn(OptionalInt.of(30));
        when(disponibilidadService.slotValido(TENANT, 1L, FECHA, "10:00", 30)).thenReturn(true);
        when(disponibilidadService.calcularHoraFin("10:00", 30)).thenReturn("10:30");
        when(disponibilidadService.validar(1L, FECHA, "10:00", "10:30")).thenReturn(true);
        when(turnoRepository.saveAndFlush(any(Turno.class)))
            .thenThrow(new org.springframework.dao.DataIntegrityViolationException("uq_turnos_barbero_fecha_hora_activo"));

        assertRechazo(HttpStatus.CONFLICT);
        verify(disponibilidadCache, never()).evictTenant(any());
    }

    @Test
    void reservaValida_guardaConHoraFin() {
        when(tenantConfigService.getTenant(TENANT)).thenReturn(tenant(true));
        relojFijo();
        when(barberoRepository.bloquearParaReserva(TENANT, 1L)).thenReturn(Optional.of(new Barbero()));
        when(disponibilidadService.buscarDuracion(TENANT, "Corte")).thenReturn(OptionalInt.of(30));
        when(disponibilidadService.slotValido(TENANT, 1L, FECHA, "10:00", 30)).thenReturn(true);
        when(disponibilidadService.calcularHoraFin("10:00", 30)).thenReturn("10:30");
        when(disponibilidadService.validar(1L, FECHA, "10:00", "10:30")).thenReturn(true);
        when(turnoRepository.saveAndFlush(any(Turno.class))).thenAnswer(i -> i.getArgument(0));

        Turno guardado = service.crear(TENANT, request);
        verify(disponibilidadCache).evictTenant(TENANT);

        assertEquals("10:30", guardado.getHoraFin());
        assertEquals("RESERVADO", guardado.getEstado());
        assertEquals(TENANT, guardado.getTenantId());
    }
}
