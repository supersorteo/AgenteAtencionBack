package com.agente.atencion.service.google;

import com.agente.atencion.entity.TareaCalendario;
import com.agente.atencion.entity.Turno;
import com.agente.atencion.repository.GoogleConexionRepository;
import com.agente.atencion.repository.TareaCalendarioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CalendarioServiceTest {

    @Mock TareaCalendarioRepository tareas;
    @Mock GoogleConexionRepository conexiones;
    @InjectMocks CalendarioService service;

    @Test
    void sinCuentaConectadaNoSeAnotaNada() {
        service.anotarCreacion(turno());

        verify(tareas, never()).save(any());
    }

    @Test
    void conCuentaConectadaSeAnotaConUnIdValidoParaGoogle() {
        when(conexiones.existsById("sur")).thenReturn(true);

        service.anotarCreacion(turno());

        ArgumentCaptor<TareaCalendario> tarea = ArgumentCaptor.forClass(TareaCalendario.class);
        verify(tareas).save(tarea.capture());
        assertThat(tarea.getValue().getTurnoId()).isEqualTo(7L);
        assertThat(tarea.getValue().getEventoId()).matches("[a-v0-9]{5,1024}");
    }

    private Turno turno() {
        Turno turno = new Turno();
        turno.setId(7L);
        turno.setTenantId("sur");
        return turno;
    }
}
