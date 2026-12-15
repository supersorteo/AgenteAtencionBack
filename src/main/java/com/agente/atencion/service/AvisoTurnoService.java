package com.agente.atencion.service;

import com.agente.atencion.entity.NegocioConfig;
import com.agente.atencion.entity.TipoCorreo;
import com.agente.atencion.entity.Turno;
import com.agente.atencion.repository.BarberoRepository;
import com.agente.atencion.repository.NegocioConfigRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class AvisoTurnoService {

    private final CorreoService correos;
    private final BarberoRepository barberos;
    private final NegocioConfigRepository configuraciones;

    public AvisoTurnoService(CorreoService correos, BarberoRepository barberos, NegocioConfigRepository configuraciones) {
        this.correos = correos;
        this.barberos = barberos;
        this.configuraciones = configuraciones;
    }

    // La referencia lleva al barbero: una reasignación genera su propio aviso para el barbero nuevo
    @Transactional(propagation = Propagation.MANDATORY)
    public void turnoAsignado(Turno turno) {
        if (esDemo(turno)) return;
        emailDelBarberoODelLocal(turno).ifPresent(destino ->
            correos.encolarAviso(TipoCorreo.AVISO_RESERVA, turno.getId() + ":" + turno.getBarberoId(), destino));
    }

    // Se avisa a la otra parte: si el propio barbero cancela, el aviso va al local y no a él mismo
    @Transactional(propagation = Propagation.MANDATORY)
    public void turnoCancelado(Turno turno, boolean loCanceloElBarbero) {
        if (esDemo(turno)) return;
        Optional<String> destino = loCanceloElBarbero ? emailDelLocal(turno) : emailDelBarberoODelLocal(turno);
        destino.ifPresent(email -> correos.encolarAviso(TipoCorreo.AVISO_CANCELACION, String.valueOf(turno.getId()), email));
    }

    private Optional<String> emailDelBarberoODelLocal(Turno turno) {
        Optional<String> delBarbero = turno.getBarberoId() == null ? Optional.empty()
            : barberos.findById(turno.getBarberoId())
                .filter(b -> turno.getTenantId().equals(b.getTenantId()))
                .flatMap(b -> limpio(b.getEmail()));
        return delBarbero.isPresent() ? delBarbero : emailDelLocal(turno);
    }

    private Optional<String> emailDelLocal(Turno turno) {
        return configuraciones.findById(turno.getTenantId()).map(NegocioConfig::getEmail).flatMap(this::limpio);
    }

    private Optional<String> limpio(String email) {
        return Optional.ofNullable(email).map(String::trim).filter(e -> !e.isEmpty()).map(String::toLowerCase);
    }

    // La demo es pública: con ella cualquiera podría provocar correos a terceros
    private boolean esDemo(Turno turno) {
        return SuscripcionService.DEMO_SLUG.equals(turno.getTenantId());
    }
}
