package com.agente.atencion.service.correo;

import com.agente.atencion.entity.Correo;
import com.agente.atencion.entity.EstadoCorreo;
import com.agente.atencion.entity.EstadoPago;
import com.agente.atencion.entity.Pago;
import com.agente.atencion.repository.CorreoRepository;
import com.agente.atencion.repository.PagoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Component
@ConditionalOnProperty(name = "app.correo.enabled", havingValue = "true")
public class CorreoEnvioJob {

    private static final Logger log = LoggerFactory.getLogger(CorreoEnvioJob.class);
    private static final List<Duration> ESPERAS = List.of(
        Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30), Duration.ofHours(2));

    private final CorreoRepository correos;
    private final PagoRepository pagos;
    private final EnviadorCorreo enviador;
    private final Clock reloj;

    @Autowired
    public CorreoEnvioJob(CorreoRepository correos, PagoRepository pagos, EnviadorCorreo enviador) {
        this(correos, pagos, enviador, Clock.systemDefaultZone());
    }

    CorreoEnvioJob(CorreoRepository correos, PagoRepository pagos, EnviadorCorreo enviador, Clock reloj) {
        this.correos = correos;
        this.pagos = pagos;
        this.enviador = enviador;
        this.reloj = reloj;
    }

    // Sin @Transactional: no se retiene una conexión mientras se habla con el proveedor.
    // Si el proceso cae entre enviar y guardar, el correo sale otra vez (entrega "al menos una vez").
    @Scheduled(initialDelayString = "PT30S", fixedDelayString = "PT1M")
    public void enviarPendientes() {
        for (Correo correo : correos.findTop20ByEstadoAndProximoIntentoAtLessThanEqualOrderByProximoIntentoAt(
                EstadoCorreo.PENDIENTE, LocalDateTime.now(reloj))) {
            procesar(correo);
        }
    }

    private void procesar(Correo correo) {
        try {
            Pago pago = pagos.findByReferencia(correo.getReferencia()).orElse(null);
            if (pago == null || pago.getEstado() != EstadoPago.APROBADO) {
                correo.setEstado(EstadoCorreo.CANCELADO);
            } else {
                enviador.enviar(correo.getDestinatario(), "Tu código de acceso a Corteo",
                    "Gracias por tu compra. Tu código de acceso es: " + pago.getCodigoGenerado());
                correo.setEstado(EstadoCorreo.ENVIADO);
                correo.setEnviadoAt(LocalDateTime.now(reloj));
                correo.setError(null);
            }
        } catch (RuntimeException e) {
            anotarFallo(correo, e);
        }
        correos.save(correo);
    }

    private void anotarFallo(Correo correo, RuntimeException e) {
        correo.setIntentos(correo.getIntentos() + 1);
        String error = String.valueOf(e.getMessage());
        correo.setError(error.length() <= 500 ? error : error.substring(0, 500));
        if (correo.getIntentos() > ESPERAS.size()) {
            correo.setEstado(EstadoCorreo.FALLIDO);
            log.warn("Correo {} abandonado tras {} intentos", correo.getId(), correo.getIntentos());
        } else {
            correo.setProximoIntentoAt(LocalDateTime.now(reloj).plus(ESPERAS.get(correo.getIntentos() - 1)));
        }
    }
}
