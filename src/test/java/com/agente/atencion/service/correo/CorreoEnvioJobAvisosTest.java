package com.agente.atencion.service.correo;

import com.agente.atencion.entity.Barbero;
import com.agente.atencion.entity.Correo;
import com.agente.atencion.entity.EstadoCorreo;
import com.agente.atencion.entity.Tenant;
import com.agente.atencion.entity.TipoCorreo;
import com.agente.atencion.entity.Turno;
import com.agente.atencion.repository.BarberoRepository;
import com.agente.atencion.repository.CorreoRepository;
import com.agente.atencion.repository.PagoRepository;
import com.agente.atencion.repository.TenantRepository;
import com.agente.atencion.repository.TurnoRepository;
import com.agente.atencion.service.TenantClockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CorreoEnvioJobAvisosTest {

    @Mock CorreoRepository correos;
    @Mock PagoRepository pagos;
    @Mock EnviadorCorreo enviador;
    @Mock TurnoRepository turnos;
    @Mock TenantRepository tenants;
    @Mock BarberoRepository barberos;
    @Mock TenantClockService relojes;

    private CorreoEnvioJob job;
    private Turno turno;

    @BeforeEach
    void preparar() {
        Clock reloj = Clock.fixed(Instant.parse("2026-12-14T12:00:00Z"), ZoneOffset.UTC);
        job = new CorreoEnvioJob(correos, pagos, turnos, tenants, barberos, relojes, enviador, reloj);
        turno = new Turno();
        turno.setTenantId("sur");
        turno.setBarberoId(3L);
        turno.setPaciente("Juan Pérez");
        turno.setTelefono("+59896123456");
        turno.setServicio("Corte");
        turno.setFecha(LocalDate.of(2026, 12, 20));
        turno.setHora("10:00");
        turno.setEstado("RESERVADO");
        lenient().when(turnos.findById(7L)).thenReturn(Optional.of(turno));
        lenient().when(relojes.clockFor("sur")).thenReturn(Clock.system(ZoneOffset.UTC));
        Tenant negocio = new Tenant();
        negocio.setNombre("Barbería Sur");
        lenient().when(tenants.findById("sur")).thenReturn(Optional.of(negocio));
        Barbero pedro = new Barbero();
        pedro.setNombre("Pedro");
        lenient().when(barberos.findById(3L)).thenReturn(Optional.of(pedro));
    }

    private Correo encolado(TipoCorreo tipo, String referencia) {
        Correo c = new Correo();
        c.setTipo(tipo);
        c.setReferencia(referencia);
        c.setDestinatario("pedro@correo.com");
        c.setEstado(EstadoCorreo.PENDIENTE);
        when(correos.findTop20ByEstadoAndProximoIntentoAtLessThanEqualOrderByProximoIntentoAt(
            eq(EstadoCorreo.PENDIENTE), any())).thenReturn(List.of(c));
        return c;
    }

    @Test
    void elAvisoDeReservaLlevaClienteTelefonoYBarbero() {
        Correo correo = encolado(TipoCorreo.AVISO_RESERVA, "7:3");

        job.enviarPendientes();

        ArgumentCaptor<String> asunto = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> cuerpo = ArgumentCaptor.forClass(String.class);
        verify(enviador).enviar(eq("pedro@correo.com"), asunto.capture(), cuerpo.capture());
        assertThat(asunto.getValue()).isEqualTo("Nueva reserva en Barbería Sur");
        assertThat(cuerpo.getValue()).contains("Juan Pérez", "+59896123456", "Corte", "20/12/2026", "10:00", "Pedro");
        assertThat(correo.getEstado()).isEqualTo(EstadoCorreo.ENVIADO);
    }

    @Test
    void elAsuntoNuncaLlevaTextoDelCliente() {
        turno.setPaciente("Juan\r\nBcc: victima@correo.com");
        encolado(TipoCorreo.AVISO_RESERVA, "7:3");

        job.enviarPendientes();

        ArgumentCaptor<String> asunto = ArgumentCaptor.forClass(String.class);
        verify(enviador).enviar(anyString(), asunto.capture(), anyString());
        assertThat(asunto.getValue()).doesNotContain("Juan", "Bcc");
    }

    @Test
    void siElTurnoSeReasignoElAvisoAlBarberoAnteriorSeDescarta() {
        turno.setBarberoId(9L);
        Correo correo = encolado(TipoCorreo.AVISO_RESERVA, "7:3");

        job.enviarPendientes();

        verify(enviador, never()).enviar(anyString(), anyString(), anyString());
        assertThat(correo.getEstado()).isEqualTo(EstadoCorreo.CANCELADO);
    }

    @Test
    void siElTurnoYaSeCanceloNoSeAvisaDeLaReserva() {
        turno.setEstado("CANCELADO");
        Correo correo = encolado(TipoCorreo.AVISO_RESERVA, "7:3");

        job.enviarPendientes();

        verify(enviador, never()).enviar(anyString(), anyString(), anyString());
        assertThat(correo.getEstado()).isEqualTo(EstadoCorreo.CANCELADO);
    }

    @Test
    void elAvisoDeCancelacionSeEnviaSoloSiElTurnoEstaCancelado() {
        turno.setEstado("CANCELADO");
        Correo correo = encolado(TipoCorreo.AVISO_CANCELACION, "7");

        job.enviarPendientes();

        ArgumentCaptor<String> cuerpo = ArgumentCaptor.forClass(String.class);
        verify(enviador).enviar(eq("pedro@correo.com"), eq("Reserva cancelada en Barbería Sur"), cuerpo.capture());
        assertThat(cuerpo.getValue()).contains("Se canceló una reserva", "Juan Pérez");
        assertThat(correo.getEstado()).isEqualTo(EstadoCorreo.ENVIADO);
    }

    @Test
    void unaCancelacionRevertidaNoSeEnvia() {
        Correo correo = encolado(TipoCorreo.AVISO_CANCELACION, "7");

        job.enviarPendientes();

        verify(enviador, never()).enviar(anyString(), anyString(), anyString());
        assertThat(correo.getEstado()).isEqualTo(EstadoCorreo.CANCELADO);
    }

    @Test
    void unTurnoSinTelefonoMuestraUnaRaya() {
        turno.setTelefono(null);
        encolado(TipoCorreo.AVISO_RESERVA, "7:3");

        job.enviarPendientes();

        ArgumentCaptor<String> cuerpo = ArgumentCaptor.forClass(String.class);
        verify(enviador).enviar(anyString(), anyString(), cuerpo.capture());
        assertThat(cuerpo.getValue()).contains("Teléfono: —");
    }
}
