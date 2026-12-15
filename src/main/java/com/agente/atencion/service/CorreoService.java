package com.agente.atencion.service;

import com.agente.atencion.entity.Correo;
import com.agente.atencion.entity.EstadoCorreo;
import com.agente.atencion.entity.TipoCorreo;
import com.agente.atencion.repository.CorreoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class CorreoService {

    private static final Logger log = LoggerFactory.getLogger(CorreoService.class);
    static final int MAXIMO_CONFIRMACIONES_POR_DIA = 3;
    static final int MAXIMO_AVISOS_POR_HORA = 20;

    private final CorreoRepository correos;

    public CorreoService(CorreoRepository correos) {
        this.correos = correos;
    }

    // Reservar no requiere cuenta: el tope evita llenarle la casilla a un tercero
    @Transactional(propagation = Propagation.MANDATORY)
    public void encolarConfirmacionTurno(Long turnoId, String destinatario) {
        long recientes = correos.countByDestinatarioAndTipoAndCreadoAtAfter(
            destinatario, TipoCorreo.CONFIRMACION_TURNO, LocalDateTime.now().minusDays(1));
        if (recientes >= MAXIMO_CONFIRMACIONES_POR_DIA) {
            log.warn("Confirmación del turno {} omitida: tope diario por destinatario", turnoId);
            return;
        }
        encolar(TipoCorreo.CONFIRMACION_TURNO, String.valueOf(turnoId), destinatario);
    }

    // Reservar no requiere cuenta: el tope por hora evita inundar la casilla de un barbero con reservas falsas
    @Transactional(propagation = Propagation.MANDATORY)
    public void encolarAviso(TipoCorreo tipo, String referencia, String destinatario) {
        if (correos.existsByTipoAndReferencia(tipo, referencia)) return;
        long recientes = correos.countByDestinatarioAndTipoAndCreadoAtAfter(
            destinatario, tipo, LocalDateTime.now().minusHours(1));
        if (recientes >= MAXIMO_AVISOS_POR_HORA) {
            log.warn("Aviso {} {} omitido: tope por hora para el destinatario", tipo, referencia);
            return;
        }
        encolar(tipo, referencia, destinatario);
    }

    // Exigir la confirmación previa hereda el tope diario y la exclusión de la demo
    @Transactional
    public void encolarRecordatorio(Long turnoId, String destinatario) {
        String referencia = String.valueOf(turnoId);
        if (correos.existsByTipoAndReferencia(TipoCorreo.CONFIRMACION_TURNO, referencia)
                && !correos.existsByTipoAndReferencia(TipoCorreo.RECORDATORIO_TURNO, referencia)) {
            encolar(TipoCorreo.RECORDATORIO_TURNO, referencia, destinatario);
        }
    }

    // MANDATORY: el correo se guarda junto con lo que lo origina, o no se guarda ninguno de los dos
    @Transactional(propagation = Propagation.MANDATORY)
    public void encolar(TipoCorreo tipo, String referencia, String destinatario) {
        Correo correo = new Correo();
        correo.setTipo(tipo);
        correo.setReferencia(referencia);
        correo.setDestinatario(destinatario);
        correo.setEstado(EstadoCorreo.PENDIENTE);
        correo.setCreadoAt(LocalDateTime.now());
        correo.setProximoIntentoAt(correo.getCreadoAt());
        correos.save(correo);
    }
}
