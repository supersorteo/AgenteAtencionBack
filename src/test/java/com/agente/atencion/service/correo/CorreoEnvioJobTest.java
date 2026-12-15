package com.agente.atencion.service.correo;

import com.agente.atencion.entity.Correo;
import com.agente.atencion.entity.EstadoCorreo;
import com.agente.atencion.entity.EstadoPago;
import com.agente.atencion.entity.Pago;
import com.agente.atencion.entity.TipoCorreo;
import com.agente.atencion.repository.CorreoRepository;
import com.agente.atencion.repository.PagoRepository;
import com.agente.atencion.repository.TenantRepository;
import com.agente.atencion.repository.TurnoRepository;
import com.agente.atencion.service.TenantClockService;
import com.agente.atencion.entity.Tenant;
import com.agente.atencion.entity.Turno;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CorreoEnvioJobTest {

    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 14, 12, 0);

    @Mock CorreoRepository correos;
    @Mock PagoRepository pagos;
    @Mock EnviadorCorreo enviador;
    @Mock TurnoRepository turnos;
    @Mock TenantRepository tenants;
    @Mock com.agente.atencion.repository.BarberoRepository barberos;
    @Mock TenantClockService relojes;

    private CorreoEnvioJob job;

    @BeforeEach
    void preparar() {
        Clock reloj = Clock.fixed(Instant.parse("2026-12-14T12:00:00Z"), ZoneOffset.UTC);
        job = new CorreoEnvioJob(correos, pagos, turnos, tenants, barberos, relojes, enviador, reloj);
    }

    @Test
    void enviaElCodigoYLoMarcaEnviado() {
        Correo correo = pendiente("ref-1", "a@correo.com");
        orden("ref-1", EstadoPago.APROBADO);

        job.enviarPendientes();

        ArgumentCaptor<String> cuerpo = ArgumentCaptor.forClass(String.class);
        verify(enviador).enviar(eq("a@correo.com"), anyString(), cuerpo.capture());
        assertThat(cuerpo.getValue()).contains("EMP-CODIGO");
        assertThat(correo.getEstado()).isEqualTo(EstadoCorreo.ENVIADO);
        assertThat(correo.getEnviadoAt()).isEqualTo(AHORA);
        verify(correos).save(correo);
    }

    @Test
    void unEnvioFallidoSeReprograma() {
        Correo correo = pendiente("ref-1", "a@correo.com");
        orden("ref-1", EstadoPago.APROBADO);
        falla("a@correo.com");

        job.enviarPendientes();

        assertThat(correo.getEstado()).isEqualTo(EstadoCorreo.PENDIENTE);
        assertThat(correo.getIntentos()).isEqualTo(1);
        assertThat(correo.getProximoIntentoAt()).isEqualTo(AHORA.plusMinutes(1));
        assertThat(correo.getError()).isEqualTo("proveedor caído");
    }

    @Test
    void alQuintoFalloSeAbandona() {
        Correo correo = pendiente("ref-1", "a@correo.com");
        correo.setIntentos(4);
        orden("ref-1", EstadoPago.APROBADO);
        falla("a@correo.com");

        job.enviarPendientes();

        assertThat(correo.getEstado()).isEqualTo(EstadoCorreo.FALLIDO);
        assertThat(correo.getIntentos()).isEqualTo(5);
    }

    @Test
    void unaOrdenReembolsadaNoEnviaElCodigo() {
        Correo correo = pendiente("ref-1", "a@correo.com");
        orden("ref-1", EstadoPago.REEMBOLSADO);

        job.enviarPendientes();

        verify(enviador, never()).enviar(anyString(), anyString(), anyString());
        assertThat(correo.getEstado()).isEqualTo(EstadoCorreo.CANCELADO);
    }

    @Test
    void unFalloNoFrenaALosDemas() {
        Correo primero = correo("ref-1", "a@correo.com");
        Correo segundo = correo("ref-2", "b@correo.com");
        cola(primero, segundo);
        orden("ref-1", EstadoPago.APROBADO);
        orden("ref-2", EstadoPago.APROBADO);
        falla("a@correo.com");

        job.enviarPendientes();

        assertThat(segundo.getEstado()).isEqualTo(EstadoCorreo.ENVIADO);
    }

    @Test
    void confirmacionDeTurno_llevaNegocioServicioFechaYHoraPeroNoElNombreDelCliente() {
        Correo correo = confirmacion();
        turno("RESERVADO");
        Tenant negocio = new Tenant();
        negocio.setNombre("Barbería Sur");
        when(tenants.findById("sur")).thenReturn(Optional.of(negocio));

        job.enviarPendientes();

        ArgumentCaptor<String> cuerpo = ArgumentCaptor.forClass(String.class);
        verify(enviador).enviar(eq("a@correo.com"), anyString(), cuerpo.capture());
        assertThat(cuerpo.getValue()).contains("Barbería Sur", "Corte", "20/12/2026", "10:00")
            .doesNotContain("texto del cliente");
        assertThat(correo.getEstado()).isEqualTo(EstadoCorreo.ENVIADO);
    }

    @Test
    void unTurnoCanceladoNoSeConfirma() {
        Correo correo = confirmacion();
        turno("CANCELADO");

        job.enviarPendientes();

        verify(enviador, never()).enviar(anyString(), anyString(), anyString());
        assertThat(correo.getEstado()).isEqualTo(EstadoCorreo.CANCELADO);
    }

    @Test
    void unTurnoQueYaPasoNoSeAvisa() {
        Correo correo = confirmacion();
        correo.setTipo(TipoCorreo.RECORDATORIO_TURNO);
        Turno turno = new Turno();
        turno.setTenantId("sur");
        turno.setFecha(LocalDate.of(2026, 12, 13));
        turno.setHora("10:00");
        when(turnos.findById(7L)).thenReturn(Optional.of(turno));
        when(relojes.clockFor("sur")).thenReturn(Clock.system(ZoneOffset.UTC));

        job.enviarPendientes();

        verify(enviador, never()).enviar(anyString(), anyString(), anyString());
        assertThat(correo.getEstado()).isEqualTo(EstadoCorreo.CANCELADO);
    }

    private Correo confirmacion() {
        Correo correo = pendiente("7", "a@correo.com");
        correo.setTipo(TipoCorreo.CONFIRMACION_TURNO);
        return correo;
    }

    private void turno(String estado) {
        Turno turno = new Turno();
        turno.setTenantId("sur");
        turno.setPaciente("texto del cliente");
        turno.setServicio("Corte");
        turno.setFecha(LocalDate.of(2026, 12, 20));
        turno.setHora("10:00");
        turno.setEstado(estado);
        when(turnos.findById(7L)).thenReturn(Optional.of(turno));
        if (!"CANCELADO".equals(estado)) {
            when(relojes.clockFor("sur")).thenReturn(Clock.system(ZoneOffset.UTC));
        }
    }

    private void falla(String destinatario) {
        doThrow(new IllegalStateException("proveedor caído"))
            .when(enviador).enviar(eq(destinatario), anyString(), anyString());
    }

    private Correo pendiente(String referencia, String destinatario) {
        Correo correo = correo(referencia, destinatario);
        cola(correo);
        return correo;
    }

    private void cola(Correo... pendientes) {
        when(correos.findTop20ByEstadoAndProximoIntentoAtLessThanEqualOrderByProximoIntentoAt(
            eq(EstadoCorreo.PENDIENTE), any())).thenReturn(List.of(pendientes));
    }

    private Correo correo(String referencia, String destinatario) {
        Correo correo = new Correo();
        correo.setTipo(TipoCorreo.CODIGO_ACCESO);
        correo.setReferencia(referencia);
        correo.setDestinatario(destinatario);
        correo.setEstado(EstadoCorreo.PENDIENTE);
        return correo;
    }

    private void orden(String referencia, EstadoPago estado) {
        Pago pago = new Pago();
        pago.setEstado(estado);
        pago.setCodigoGenerado("EMP-CODIGO");
        when(pagos.findByReferencia(referencia)).thenReturn(Optional.of(pago));
    }
}
