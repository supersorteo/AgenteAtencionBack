package com.agente.atencion.service;

import com.agente.atencion.entity.Turno;
import com.agente.atencion.repository.BarberoRepository;
import com.agente.atencion.repository.BloqueoHorarioRepository;
import com.agente.atencion.repository.HorarioBarberoRepository;
import com.agente.atencion.repository.TurnoRepository;
import com.agente.atencion.repository.UsuarioRepository;
import com.agente.atencion.security.AuthCacheService;
import com.agente.atencion.service.google.CalendarioService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BarberoServiceTest {

    @Mock BarberoRepository barberoRepository;
    @Mock HorarioBarberoRepository horarioRepository;
    @Mock TurnoRepository turnoRepository;
    @Mock BloqueoHorarioRepository bloqueoRepository;
    @Mock UsuarioRepository usuarioRepository;
    @Mock AuthCacheService authCache;
    @Mock PlanLimitesService planLimites;
    @Mock CalendarioService calendarioService;
    @InjectMocks BarberoService service;

    @Test
    void alEliminarUnBarberoAnotaElBorradoDeSusEventosAntesDeBorrarLosTurnos() {
        Turno turno = new Turno();
        turno.setId(7L);
        when(turnoRepository.findByBarberoId(3L)).thenReturn(List.of(turno));

        service.eliminarConCascade("sur", 3L);

        InOrder orden = inOrder(calendarioService, turnoRepository);
        orden.verify(calendarioService).anotarBorrado(7L);
        orden.verify(turnoRepository).deleteByBarberoId(3L);
    }
}
