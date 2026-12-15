package com.agente.atencion.service.google;

import com.agente.atencion.entity.AccionCalendario;
import com.agente.atencion.entity.EstadoTarea;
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

import java.util.Optional;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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

    @Test
    void alCancelar_anotaElBorradoDelMismoEventoYAnulaLaCreacionPendiente() {
        TareaCalendario creacion = creacion(EstadoTarea.PENDIENTE);

        service.anotarBorrado(7L);

        ArgumentCaptor<TareaCalendario> guardadas = ArgumentCaptor.forClass(TareaCalendario.class);
        verify(tareas, times(2)).save(guardadas.capture());
        assertThat(creacion.getEstado()).isEqualTo(EstadoTarea.CANCELADA);
        TareaCalendario borrado = guardadas.getAllValues().get(1);
        assertThat(borrado.getAccion()).isEqualTo(AccionCalendario.BORRAR);
        assertThat(borrado.getEventoId()).isEqualTo("corteoabc");
    }

    @Test
    void unTurnoSinEventoNoAnotaBorrado() {
        service.anotarBorrado(7L);

        verify(tareas, never()).save(any());
    }

    @Test
    void cancelarDosVecesNoAnotaDosBorrados() {
        creacion(EstadoTarea.HECHA);
        when(tareas.findByTurnoIdAndAccion(7L, AccionCalendario.BORRAR))
            .thenReturn(Optional.of(new TareaCalendario()));

        service.anotarBorrado(7L);

        verify(tareas, never()).save(any());
    }

    @Test
    void reasignarDosVecesReutilizaLaMismaTarea() {
        creacion(EstadoTarea.HECHA);
        TareaCalendario anterior = new TareaCalendario();
        anterior.setEstado(EstadoTarea.HECHA);
        anterior.setIntentos(3);
        when(tareas.findByTurnoIdAndAccion(7L, AccionCalendario.ACTUALIZAR)).thenReturn(Optional.of(anterior));

        service.anotarActualizacion(7L);

        verify(tareas).save(anterior);
        assertThat(anterior.getEstado()).isEqualTo(EstadoTarea.PENDIENTE);
        assertThat(anterior.getIntentos()).isZero();
    }

    @Test
    void reasignarUnTurnoSinEventoNoAnotaNada() {
        service.anotarActualizacion(7L);

        verify(tareas, never()).save(any());
    }

    private TareaCalendario creacion(EstadoTarea estado) {
        TareaCalendario tarea = new TareaCalendario();
        tarea.setTurnoId(7L);
        tarea.setTenantId("sur");
        tarea.setEventoId("corteoabc");
        tarea.setEstado(estado);
        when(tareas.findByTurnoIdAndAccion(7L, AccionCalendario.CREAR)).thenReturn(Optional.of(tarea));
        return tarea;
    }

    private Turno turno() {
        Turno turno = new Turno();
        turno.setId(7L);
        turno.setTenantId("sur");
        return turno;
    }
}
