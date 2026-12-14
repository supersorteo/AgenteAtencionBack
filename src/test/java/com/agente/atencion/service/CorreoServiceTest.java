package com.agente.atencion.service;

import com.agente.atencion.entity.Correo;
import com.agente.atencion.entity.TipoCorreo;
import com.agente.atencion.repository.CorreoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CorreoServiceTest {

    @Mock CorreoRepository correos;
    @InjectMocks CorreoService service;

    @Test
    void elTercerCorreoDelDiaSeEncola() {
        yaTiene(2);

        service.encolarConfirmacionTurno(7L, "a@correo.com");

        ArgumentCaptor<Correo> correo = ArgumentCaptor.forClass(Correo.class);
        verify(correos).save(correo.capture());
        assertThat(correo.getValue().getTipo()).isEqualTo(TipoCorreo.CONFIRMACION_TURNO);
        assertThat(correo.getValue().getReferencia()).isEqualTo("7");
    }

    @Test
    void elCuartoCorreoDelDiaALaMismaDireccionNoSeEncola() {
        yaTiene(3);

        service.encolarConfirmacionTurno(7L, "a@correo.com");

        verify(correos, never()).save(any());
    }

    @Test
    void recordatorio_soloSiElTurnoTuvoConfirmacion() {
        service.encolarRecordatorio(7L, "a@correo.com");

        verify(correos, never()).save(any());
    }

    @Test
    void recordatorio_seEncolaUnaSolaVez() {
        when(correos.existsByTipoAndReferencia(TipoCorreo.CONFIRMACION_TURNO, "7")).thenReturn(true);
        when(correos.existsByTipoAndReferencia(TipoCorreo.RECORDATORIO_TURNO, "7")).thenReturn(false, true);

        service.encolarRecordatorio(7L, "a@correo.com");
        service.encolarRecordatorio(7L, "a@correo.com");

        verify(correos).save(any());
    }

    private void yaTiene(long cantidad) {
        when(correos.countByDestinatarioAndTipoAndCreadoAtAfter(
            eq("a@correo.com"), eq(TipoCorreo.CONFIRMACION_TURNO), any())).thenReturn(cantidad);
    }
}
