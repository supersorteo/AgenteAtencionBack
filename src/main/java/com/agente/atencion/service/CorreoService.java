package com.agente.atencion.service;

import com.agente.atencion.entity.Correo;
import com.agente.atencion.entity.EstadoCorreo;
import com.agente.atencion.entity.TipoCorreo;
import com.agente.atencion.repository.CorreoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class CorreoService {

    private final CorreoRepository correos;

    public CorreoService(CorreoRepository correos) {
        this.correos = correos;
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
