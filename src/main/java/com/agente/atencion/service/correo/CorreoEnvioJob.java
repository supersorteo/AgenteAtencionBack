package com.agente.atencion.service.correo;

import com.agente.atencion.entity.Correo;
import com.agente.atencion.entity.EstadoCorreo;
import com.agente.atencion.entity.EstadoPago;
import com.agente.atencion.entity.Turno;
import com.agente.atencion.repository.BarberoRepository;
import com.agente.atencion.repository.CorreoRepository;
import com.agente.atencion.repository.PagoRepository;
import com.agente.atencion.repository.TenantRepository;
import com.agente.atencion.repository.TurnoRepository;
import com.agente.atencion.service.TenantClockService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

@Component
@ConditionalOnProperty(name = "app.correo.enabled", havingValue = "true")
public class CorreoEnvioJob {

    private static final Logger log = LoggerFactory.getLogger(CorreoEnvioJob.class);
    private static final List<Duration> ESPERAS = List.of(
        Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30), Duration.ofHours(2));

    private final CorreoRepository correos;
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final PagoRepository pagos;
    private final TurnoRepository turnos;
    private final TenantRepository tenants;
    private final BarberoRepository barberos;
    private final TenantClockService relojes;
    private final EnviadorCorreo enviador;
    private final Clock reloj;

    @Autowired
    public CorreoEnvioJob(CorreoRepository correos, PagoRepository pagos, TurnoRepository turnos,
                          TenantRepository tenants, BarberoRepository barberos, TenantClockService relojes,
                          EnviadorCorreo enviador) {
        this(correos, pagos, turnos, tenants, barberos, relojes, enviador, Clock.systemDefaultZone());
    }

    CorreoEnvioJob(CorreoRepository correos, PagoRepository pagos, TurnoRepository turnos,
                   TenantRepository tenants, BarberoRepository barberos, TenantClockService relojes,
                   EnviadorCorreo enviador, Clock reloj) {
        this.correos = correos;
        this.pagos = pagos;
        this.turnos = turnos;
        this.tenants = tenants;
        this.barberos = barberos;
        this.relojes = relojes;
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
            Optional<Mensaje> mensaje = armar(correo);
            if (mensaje.isEmpty()) {
                correo.setEstado(EstadoCorreo.CANCELADO);
            } else {
                enviador.enviar(correo.getDestinatario(), mensaje.get().asunto(), mensaje.get().cuerpo());
                correo.setEstado(EstadoCorreo.ENVIADO);
                correo.setEnviadoAt(LocalDateTime.now(reloj));
                correo.setError(null);
            }
        } catch (RuntimeException e) {
            anotarFallo(correo, e);
        }
        correos.save(correo);
    }

    private record Mensaje(String asunto, String cuerpo) {}

    // Se arma al enviar: vacío significa que lo que originó el correo ya no vale
    private Optional<Mensaje> armar(Correo correo) {
        return switch (correo.getTipo()) {
            case CODIGO_ACCESO -> pagos.findByReferencia(correo.getReferencia())
                .filter(pago -> pago.getEstado() == EstadoPago.APROBADO)
                .map(pago -> new Mensaje("Tu código de acceso a Corteo",
                    "Gracias por tu compra. Tu código de acceso es: " + pago.getCodigoGenerado()));
            case CONFIRMACION_TURNO -> turnoVigente(correo)
                .map(turno -> avisoDeTurno(turno, "Turno confirmado en ", "Tu turno quedó reservado."));
            case RECORDATORIO_TURNO -> turnoVigente(correo)
                .map(turno -> avisoDeTurno(turno, "Recordatorio de tu turno en ", "Te recordamos tu turno."));
            case AVISO_RESERVA -> turnoDelAviso(correo)
                .filter(turno -> !"CANCELADO".equals(turno.getEstado()))
                .filter(turno -> turno.getBarberoId().equals(barberoDelAviso(correo)))
                .map(turno -> avisoALaBarberia(turno, "Nueva reserva en ", "Tenés una nueva reserva."));
            case AVISO_CANCELACION -> turnoDelAviso(correo)
                .filter(turno -> "CANCELADO".equals(turno.getEstado()))
                .map(turno -> avisoALaBarberia(turno, "Reserva cancelada en ", "Se canceló una reserva."));
        };
    }

    private Optional<Turno> turnoVigente(Correo correo) {
        return turnos.findById(Long.valueOf(correo.getReferencia()))
            .filter(turno -> !"CANCELADO".equals(turno.getEstado()))
            .filter(this::todaviaNoEmpezo);
    }

    // La referencia de un aviso es "turnoId" o "turnoId:barberoId"
    private Optional<Turno> turnoDelAviso(Correo correo) {
        return turnos.findById(Long.valueOf(correo.getReferencia().split(":")[0])).filter(this::todaviaNoEmpezo);
    }

    private Long barberoDelAviso(Correo correo) {
        String[] partes = correo.getReferencia().split(":");
        return partes.length > 1 ? Long.valueOf(partes[1]) : null;
    }

    private boolean todaviaNoEmpezo(Turno turno) {
        return turno.getFecha().atTime(LocalTime.parse(turno.getHora()))
            .atZone(relojes.clockFor(turno.getTenantId()).getZone()).toInstant().isAfter(reloj.instant());
    }

    // El asunto no lleva texto escrito por quien reserva: solo el cuerpo, que ve únicamente el personal del negocio
    private Mensaje avisoALaBarberia(Turno turno, String asunto, String encabezado) {
        String negocio = tenants.findById(turno.getTenantId()).map(t -> t.getNombre()).orElse("tu barbería");
        String barbero = turno.getBarberoId() == null ? "—"
            : barberos.findById(turno.getBarberoId()).map(b -> b.getNombre()).orElse("—");
        String telefono = turno.getTelefono() == null || turno.getTelefono().isBlank() ? "—" : turno.getTelefono();
        return new Mensaje(asunto + negocio,
            encabezado + "\n\nCliente: " + turno.getPaciente()
                + "\nTeléfono: " + telefono
                + "\nServicio: " + turno.getServicio()
                + "\nFecha: " + turno.getFecha().format(DIA)
                + "\nHora: " + turno.getHora()
                + "\nBarbero: " + barbero);
    }

    // Sin el nombre del cliente ni otro texto que escriba quien reserva
    private Mensaje avisoDeTurno(Turno turno, String asunto, String saludo) {
        String negocio = tenants.findById(turno.getTenantId()).map(t -> t.getNombre()).orElse("tu barbería");
        return new Mensaje(asunto + negocio,
            saludo + "\n\nNegocio: " + negocio
                + "\nServicio: " + turno.getServicio()
                + "\nFecha: " + turno.getFecha().format(DIA)
                + "\nHora: " + turno.getHora()
                + "\n\nSi no hiciste esta reserva, podés ignorar este mensaje.");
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
