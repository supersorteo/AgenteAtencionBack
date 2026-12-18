package com.agente.atencion.service;

import com.agente.atencion.controller.publicapi.PublicApiDtos.BookingRequest;
import com.agente.atencion.dto.TurnoCrearRequest;
import com.agente.atencion.entity.ApiKey;
import com.agente.atencion.entity.Barbero;
import com.agente.atencion.entity.IdempotenciaApi;
import com.agente.atencion.entity.Turno;
import com.agente.atencion.repository.BarberoRepository;
import com.agente.atencion.repository.IdempotenciaApiRepository;
import com.agente.atencion.repository.TurnoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReservaPublicaServiceTest {

    private static final String IDEM = "reserva-0001";

    private TurnoService turnoService;
    private TurnoRepository turnos;
    private BarberoRepository barberos;
    private IdempotenciaApiRepository idempotencia;
    private ReservaPublicaService service;
    private ApiKey clave;

    @BeforeEach
    void preparar() {
        turnoService = mock(TurnoService.class);
        turnos = mock(TurnoRepository.class);
        barberos = mock(BarberoRepository.class);
        idempotencia = mock(IdempotenciaApiRepository.class);
        service = new ReservaPublicaService(turnoService, turnos, barberos, idempotencia);
        clave = new ApiKey();
        clave.setId(5L);
        clave.setTenantId("sur");
        Barbero pedro = new Barbero();
        pedro.setNombre("Pedro");
        when(barberos.findById(3L)).thenReturn(Optional.of(pedro));
    }

    private BookingRequest pedido(String nombre) {
        return new BookingRequest(3L, "Corte", LocalDate.of(2027, 1, 15), "10:30", nombre, "099123456", "Juan@Correo.com");
    }

    private Turno turno(long id, String tenant) {
        Turno t = new Turno();
        t.setId(id);
        t.setTenantId(tenant);
        t.setBarberoId(3L);
        t.setServicio("Corte");
        t.setFecha(LocalDate.of(2027, 1, 15));
        t.setHora("10:30");
        t.setHoraFin("11:00");
        t.setPaciente("Juan");
        t.setTelefono("099123456");
        t.setEmail("juan@correo.com");
        t.setEstado("RESERVADO");
        return t;
    }

    @Test
    void reservaNuevaCreaElTurnoEnLaBarberiaDeLaClaveYGuardaLaIdempotencia() {
        when(idempotencia.findByApiKeyIdAndClave(5L, IDEM)).thenReturn(Optional.empty());
        when(turnoService.crear(any(), any())).thenReturn(turno(70L, "sur"));

        ReservaPublicaService.Resultado r = service.reservar(clave, IDEM, pedido(" Juan "));

        assertThat(r.repetida()).isFalse();
        assertThat(r.reserva().id()).isEqualTo(70L);
        assertThat(r.reserva().status()).isEqualTo("BOOKED");
        assertThat(r.reserva().barberName()).isEqualTo("Pedro");
        ArgumentCaptor<TurnoCrearRequest> enviado = ArgumentCaptor.forClass(TurnoCrearRequest.class);
        verify(turnoService).crear(org.mockito.ArgumentMatchers.eq("sur"), enviado.capture());
        assertThat(enviado.getValue().paciente()).isEqualTo("Juan");
        ArgumentCaptor<IdempotenciaApi> registro = ArgumentCaptor.forClass(IdempotenciaApi.class);
        verify(idempotencia).saveAndFlush(registro.capture());
        assertThat(registro.getValue().getApiKeyId()).isEqualTo(5L);
        assertThat(registro.getValue().getTurnoId()).isEqualTo(70L);
        assertThat(registro.getValue().getRequestHash()).hasSize(64);
    }

    @Test
    void laRespuestaNoIncluyeTelefonoNiEmailDelCliente() {
        when(idempotencia.findByApiKeyIdAndClave(5L, IDEM)).thenReturn(Optional.empty());
        when(turnoService.crear(any(), any())).thenReturn(turno(70L, "sur"));

        String texto = service.reservar(clave, IDEM, pedido("Juan")).reserva().toString();

        assertThat(texto).doesNotContain("099123456", "juan@correo.com");
    }

    @Test
    void repetirLaMismaSolicitudDevuelveLaMismaReservaSinCrearOtra() {
        IdempotenciaApi previo = new IdempotenciaApi();
        previo.setTurnoId(70L);
        when(idempotencia.findByApiKeyIdAndClave(5L, IDEM)).thenReturn(Optional.empty(), Optional.of(previo));
        when(turnoService.crear(any(), any())).thenReturn(turno(70L, "sur"));
        service.reservar(clave, IDEM, pedido("Juan"));
        ArgumentCaptor<IdempotenciaApi> guardado = ArgumentCaptor.forClass(IdempotenciaApi.class);
        verify(idempotencia).saveAndFlush(guardado.capture());
        previo.setRequestHash(guardado.getValue().getRequestHash());
        when(turnos.findById(70L)).thenReturn(Optional.of(turno(70L, "sur")));

        ReservaPublicaService.Resultado repetido = service.reservar(clave, IDEM, pedido("Juan"));

        assertThat(repetido.repetida()).isTrue();
        assertThat(repetido.reserva().id()).isEqualTo(70L);
        verify(turnoService, org.mockito.Mockito.times(1)).crear(any(), any());
    }

    @Test
    void lasMayusculasDelEmailNoCambianLaHuellaDeLaSolicitud() {
        IdempotenciaApi previo = new IdempotenciaApi();
        previo.setTurnoId(70L);
        when(idempotencia.findByApiKeyIdAndClave(5L, IDEM)).thenReturn(Optional.empty(), Optional.of(previo));
        when(turnoService.crear(any(), any())).thenReturn(turno(70L, "sur"));
        service.reservar(clave, IDEM, pedido("Juan"));
        ArgumentCaptor<IdempotenciaApi> guardado = ArgumentCaptor.forClass(IdempotenciaApi.class);
        verify(idempotencia).saveAndFlush(guardado.capture());
        previo.setRequestHash(guardado.getValue().getRequestHash());
        when(turnos.findById(70L)).thenReturn(Optional.of(turno(70L, "sur")));
        BookingRequest conOtrasMayusculas = new BookingRequest(3L, "Corte", LocalDate.of(2027, 1, 15), "10:30", "Juan", "099123456", "JUAN@CORREO.COM");

        assertThat(service.reservar(clave, IDEM, conOtrasMayusculas).repetida()).isTrue();
    }

    @Test
    void mismaClaveConOtroContenidoDa422() {
        IdempotenciaApi previo = new IdempotenciaApi();
        previo.setTurnoId(70L);
        previo.setRequestHash("otra-huella");
        when(idempotencia.findByApiKeyIdAndClave(5L, IDEM)).thenReturn(Optional.of(previo));

        assertThatThrownBy(() -> service.reservar(clave, IDEM, pedido("Juan")))
            .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
        verify(turnoService, never()).crear(any(), any());
    }

    @Test
    void sinClaveDeIdempotenciaOMalFormadaDa400() {
        for (String mala : new String[]{null, "", "corta", "con espacios  aqui", "x".repeat(65), "a;b;c;d;e;f"}) {
            assertThatThrownBy(() -> service.reservar(clave, mala, pedido("Juan")))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        }
        verify(turnoService, never()).crear(any(), any());
    }

    @Test
    void unaCarreraEnElRegistroDeIdempotenciaDa409() {
        when(idempotencia.findByApiKeyIdAndClave(5L, IDEM)).thenReturn(Optional.empty());
        when(turnoService.crear(any(), any())).thenReturn(turno(70L, "sur"));
        when(idempotencia.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicada"));

        assertThatThrownBy(() -> service.reservar(clave, IDEM, pedido("Juan")))
            .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void siFallaLaReservaNoSeGuardaIdempotencia() {
        when(idempotencia.findByApiKeyIdAndClave(5L, IDEM)).thenReturn(Optional.empty());
        when(turnoService.crear(any(), any())).thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "ocupado"));

        assertThatThrownBy(() -> service.reservar(clave, IDEM, pedido("Juan"))).isInstanceOf(ResponseStatusException.class);
        verify(idempotencia, never()).saveAndFlush(any());
    }

    @Test
    void consultarUnaReservaDeOtraBarberiaDa404() {
        when(turnos.findById(70L)).thenReturn(Optional.of(turno(70L, "norte")));

        assertThatThrownBy(() -> service.obtener(clave, 70L))
            .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void consultarUnaReservaCreadaPorOtraClaveDeLaMismaBarberiaDa404() {
        when(turnos.findById(70L)).thenReturn(Optional.of(turno(70L, "sur")));
        when(idempotencia.existsByApiKeyIdAndTurnoId(5L, 70L)).thenReturn(false);

        assertThatThrownBy(() -> service.obtener(clave, 70L))
            .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void consultarUnaReservaPropiaLaDevuelve() {
        when(turnos.findById(70L)).thenReturn(Optional.of(turno(70L, "sur")));
        when(idempotencia.existsByApiKeyIdAndTurnoId(5L, 70L)).thenReturn(true);

        assertThat(service.obtener(clave, 70L).barberName()).isEqualTo("Pedro");
    }

    @Test
    void traduceLosEstadosInternos() {
        assertThat(ReservaPublicaService.estado("RESERVADO")).isEqualTo("BOOKED");
        assertThat(ReservaPublicaService.estado("COMPLETADO")).isEqualTo("COMPLETED");
        assertThat(ReservaPublicaService.estado("CANCELADO")).isEqualTo("CANCELLED");
        assertThat(ReservaPublicaService.estado(null)).isEqualTo("UNKNOWN");
    }
}
