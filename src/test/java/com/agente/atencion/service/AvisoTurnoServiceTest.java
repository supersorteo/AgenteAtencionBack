package com.agente.atencion.service;

import com.agente.atencion.entity.Barbero;
import com.agente.atencion.entity.NegocioConfig;
import com.agente.atencion.entity.TipoCorreo;
import com.agente.atencion.entity.Turno;
import com.agente.atencion.repository.BarberoRepository;
import com.agente.atencion.repository.NegocioConfigRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AvisoTurnoServiceTest {

    @Mock CorreoService correos;
    @Mock BarberoRepository barberos;
    @Mock NegocioConfigRepository configuraciones;
    @InjectMocks AvisoTurnoService service;

    private Turno turno(String tenant) {
        Turno t = new Turno();
        t.setId(7L);
        t.setTenantId(tenant);
        t.setBarberoId(3L);
        return t;
    }

    private void barbero(String tenant, String email) {
        Barbero b = new Barbero();
        b.setTenantId(tenant);
        b.setEmail(email);
        when(barberos.findById(3L)).thenReturn(Optional.of(b));
    }

    private void local(String email) {
        NegocioConfig c = new NegocioConfig();
        c.setEmail(email);
        when(configuraciones.findById("sur")).thenReturn(Optional.of(c));
    }

    @Test
    void laReservaVaAlBarberoConSuIdEnLaReferencia() {
        barbero("sur", " Pedro@Correo.com ");

        service.turnoAsignado(turno("sur"));

        verify(correos).encolarAviso(TipoCorreo.AVISO_RESERVA, "7:3", "pedro@correo.com");
    }

    @Test
    void sinEmailDelBarberoVaALaBarberia() {
        barbero("sur", " ");
        local("local@correo.com");

        service.turnoAsignado(turno("sur"));

        verify(correos).encolarAviso(TipoCorreo.AVISO_RESERVA, "7:3", "local@correo.com");
    }

    @Test
    void sinNingunEmailNoSeEncolaNada() {
        barbero("sur", null);
        local(null);

        service.turnoAsignado(turno("sur"));

        verify(correos, never()).encolarAviso(any(), anyString(), anyString());
    }

    @Test
    void unBarberoDeOtraBarberiaNoSeUsa() {
        barbero("norte", "ajeno@correo.com");
        local("local@correo.com");

        service.turnoAsignado(turno("sur"));

        verify(correos).encolarAviso(TipoCorreo.AVISO_RESERVA, "7:3", "local@correo.com");
    }

    @Test
    void siCancelaElAdmin_avisaAlBarbero() {
        barbero("sur", "pedro@correo.com");

        service.turnoCancelado(turno("sur"), false);

        verify(correos).encolarAviso(TipoCorreo.AVISO_CANCELACION, "7", "pedro@correo.com");
    }

    @Test
    void siCancelaElBarbero_avisaALaBarberiaYNoAElMismo() {
        local("local@correo.com");

        service.turnoCancelado(turno("sur"), true);

        verify(correos).encolarAviso(TipoCorreo.AVISO_CANCELACION, "7", "local@correo.com");
        verifyNoInteractions(barberos);
    }

    @Test
    void laDemoNuncaEnviaAvisos() {
        service.turnoAsignado(turno("barberia-demo"));
        service.turnoCancelado(turno("barberia-demo"), false);

        verifyNoInteractions(correos, barberos, configuraciones);
    }
}
